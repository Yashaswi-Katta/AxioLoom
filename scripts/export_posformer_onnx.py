#!/usr/bin/env python3
"""
Exports SJTU-DeepVisionLab/PosFormer (official CROHME best.ckpt) to split
Android-ready ONNX models for AxioLoom's OnnxHmerEngine:
  - hmer_encoder.onnx  (inputs: input_image [1,1,H,W], image_mask [1,H,W] -> outputs: feature_map [1,h,w,256], feature_mask [1,h,w])
  - hmer_decoder.onnx  (inputs: feature_map [1,h,w,256], feature_mask [1,h,w], tokens [1,L] -> output: logits [1,L,V])
  - hmer_vocab.txt     (line-indexed vocabulary starting with <pad>, <sos>, <eos>)

Uses pure PyTorch state-dict loading so it works cleanly on modern Python / CPU runners
without legacy pytorch-lightning 1.4.9 dependency issues.
"""
import argparse
import os
import sys
import types
import pickle
import yaml
import numpy as np
import torch
import torch.nn as nn


def install_pl_shim():
    """Minimal pytorch_lightning stub so PosFormer model files import without legacy PL 1.4.9."""
    if "pytorch_lightning" in sys.modules:
        return
    pl = types.ModuleType("pytorch_lightning")

    class LightningModule(nn.Module):
        def __init__(self, *args, **kwargs):
            super().__init__()
            self._device = torch.device("cpu")

        @property
        def device(self):
            try:
                return next(self.parameters()).device
            except StopIteration:
                return self._device

        def save_hyperparameters(self, *args, **kwargs):
            pass

    pl.LightningModule = LightningModule
    pl.LightningDataModule = object
    sys.modules["pytorch_lightning"] = pl

    if "torchmetrics" not in sys.modules:
        tm = types.ModuleType("torchmetrics")
        tm.Metric = object
        sys.modules["torchmetrics"] = tm


class EncoderWrapper(nn.Module):
    def __init__(self, encoder: nn.Module):
        super().__init__()
        self.encoder = encoder

    def forward(self, input_image: torch.Tensor, image_mask: torch.Tensor):
        # image_mask: float32 [B, H, W] where 1.0 = masked/padded, 0.0 = valid
        bool_mask = image_mask > 0.5
        feat, feat_mask = self.encoder(input_image, bool_mask)
        return feat, feat_mask.to(torch.float32)


class DecoderWrapper(nn.Module):
    def __init__(self, decoder: nn.Module):
        super().__init__()
        self.decoder = decoder

    def forward(self, feature_map: torch.Tensor, feature_mask: torch.Tensor, tokens: torch.Tensor):
        bool_mask = feature_mask > 0.5
        logits, _ = self.decoder(feature_map, bool_mask, tokens)
        return logits


def extract_substate(state_dict: dict, prefix: str) -> dict:
    out = {}
    for k, v in state_dict.items():
        if k.startswith(prefix):
            out[k[len(prefix):]] = v
    return out


def export_vocab(posformer_dir: str, out_path: str) -> int:
    dict_path = os.path.join(posformer_dir, "Pos_Former", "datamodule", "dictionary.txt")
    tokens = ["<pad>", "<sos>", "<eos>"]
    with open(dict_path, "r", encoding="utf-8") as f:
        for line in f:
            tok = line.strip()
            if tok:
                tokens.append(tok)
    with open(out_path, "w", encoding="utf-8", newline="\n") as f:
        for tok in tokens:
            f.write(tok + "\n")
    print(f"Wrote vocab ({len(tokens)} tokens) -> {out_path}")
    return len(tokens)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--posformer-dir", required=True)
    parser.add_argument("--out-dir", required=True)
    parser.add_argument("--quantize", action="store_true", help="Also produce INT8 dynamic quantized ONNX models")
    args = parser.parse_args()

    os.makedirs(args.out_dir, exist_ok=True)
    posformer_dir = os.path.abspath(args.posformer_dir)
    sys.path.insert(0, posformer_dir)

    install_pl_shim()

    from Pos_Former.model.encoder import Encoder
    from Pos_Former.model.decoder import Decoder
    from Pos_Former.model.transformer.arm import MaskBatchNorm2d

    def _onnx_safe_mask_bn(self, x: torch.Tensor, mask: torch.Tensor) -> torch.Tensor:
        mean = self.bn.running_mean.view(1, -1, 1, 1)
        var = self.bn.running_var.view(1, -1, 1, 1)
        weight = self.bn.weight.view(1, -1, 1, 1)
        bias = self.bn.bias.view(1, -1, 1, 1)
        out = (x - mean) / torch.sqrt(var + self.bn.eps) * weight + bias
        return out.masked_fill(mask, 0.0)

    MaskBatchNorm2d.forward = _onnx_safe_mask_bn

    with open(os.path.join(posformer_dir, "hparams.yaml"), "r", encoding="utf-8") as f:
        hp = yaml.safe_load(f)

    vocab_size = export_vocab(posformer_dir, os.path.join(args.out_dir, "hmer_vocab.txt"))

    print("Building Encoder and Decoder...")
    encoder = Encoder(
        d_model=hp["d_model"],
        growth_rate=hp["growth_rate"],
        num_layers=hp["num_layers"],
    )
    decoder = Decoder(
        d_model=hp["d_model"],
        nhead=hp["nhead"],
        num_decoder_layers=hp["num_decoder_layers"],
        dim_feedforward=hp["dim_feedforward"],
        dropout=0.0,
        dc=hp["dc"],
        cross_coverage=hp["cross_coverage"],
        self_coverage=hp["self_coverage"],
    )

    ckpt_path = os.path.join(posformer_dir, "lightning_logs", "version_0", "checkpoints", "best.ckpt")
    print(f"Loading checkpoint: {ckpt_path}")
    class _StubObj:
        def __init__(self, *args, **kwargs): pass
        def __setstate__(self, state): pass

    class _SafeUnpickler(pickle.Unpickler):
        def find_class(self, module, name):
            if module.startswith(("pytorch_lightning", "torchmetrics")):
                return _StubObj
            return super().find_class(module, name)

    _pickle_mod = types.SimpleNamespace(
        load=lambda f, **kw: _SafeUnpickler(f).load(),
        Unpickler=_SafeUnpickler,
        HIGHEST_PROTOCOL=pickle.HIGHEST_PROTOCOL,
        DEFAULT_PROTOCOL=pickle.DEFAULT_PROTOCOL,
        PickleError=pickle.PickleError,
        __name__="pickle",
    )
    ckpt = torch.load(ckpt_path, map_location="cpu", weights_only=False, pickle_module=_pickle_mod)
    state_dict = ckpt.get("state_dict", ckpt)

    enc_state = extract_substate(state_dict, "model.encoder.")
    dec_state = extract_substate(state_dict, "model.decoder.")
    print(f"Loaded {len(enc_state)} encoder tensors, {len(dec_state)} decoder tensors")
    encoder.load_state_dict(enc_state, strict=True)
    decoder.load_state_dict(dec_state, strict=True)
    encoder.eval()
    decoder.eval()

    enc_wrap = EncoderWrapper(encoder).eval()
    dec_wrap = DecoderWrapper(decoder).eval()

    # Sample inputs for tracing
    dummy_img = torch.zeros(1, 1, 128, 256, dtype=torch.float32)
    dummy_mask = torch.zeros(1, 128, 256, dtype=torch.float32)
    with torch.no_grad():
        pt_feat, pt_feat_mask = enc_wrap(dummy_img, dummy_mask)
        dummy_tokens = torch.tensor([[1, 11, 6, 11]], dtype=torch.long)  # <sos> 1 + 1
        pt_logits = dec_wrap(pt_feat, pt_feat_mask, dummy_tokens)

    print(f"PyTorch encoder out: feat={tuple(pt_feat.shape)}, mask={tuple(pt_feat_mask.shape)}")
    print(f"PyTorch decoder out: logits={tuple(pt_logits.shape)} (expected vocab={vocab_size})")

    enc_fp32 = os.path.join(args.out_dir, "hmer_encoder.onnx")
    dec_fp32 = os.path.join(args.out_dir, "hmer_decoder.onnx")

    print(f"Exporting {enc_fp32}...")
    torch.onnx.export(
        enc_wrap,
        (dummy_img, dummy_mask),
        enc_fp32,
        input_names=["input_image", "image_mask"],
        output_names=["feature_map", "feature_mask"],
        dynamic_axes={
            "input_image": {0: "batch", 2: "height", 3: "width"},
            "image_mask": {0: "batch", 1: "height", 2: "width"},
            "feature_map": {0: "batch", 1: "feat_h", 2: "feat_w"},
            "feature_mask": {0: "batch", 1: "feat_h", 2: "feat_w"},
        },
        opset_version=14,
        do_constant_folding=True,
        dynamo=False,
    )

    print(f"Exporting {dec_fp32}...")
    torch.onnx.export(
        dec_wrap,
        (pt_feat, pt_feat_mask, dummy_tokens),
        dec_fp32,
        input_names=["feature_map", "feature_mask", "tokens"],
        output_names=["logits"],
        dynamic_axes={
            "feature_map": {0: "batch", 1: "feat_h", 2: "feat_w"},
            "feature_mask": {0: "batch", 1: "feat_h", 2: "feat_w"},
            "tokens": {0: "batch", 1: "seq_len"},
            "logits": {0: "batch", 1: "seq_len"},
        },
        opset_version=14,
        do_constant_folding=True,
        dynamo=False,
    )

    # Verify ONNX Runtime parity
    import onnxruntime as ort
    enc_sess = ort.InferenceSession(enc_fp32, providers=["CPUExecutionProvider"])
    dec_sess = ort.InferenceSession(dec_fp32, providers=["CPUExecutionProvider"])
    ort_feat, ort_feat_mask = enc_sess.run(None, {
        "input_image": dummy_img.numpy(),
        "image_mask": dummy_mask.numpy(),
    })
    ort_logits = dec_sess.run(None, {
        "feature_map": ort_feat,
        "feature_mask": ort_feat_mask,
        "tokens": dummy_tokens.numpy(),
    })[0]

    enc_diff = float(np.max(np.abs(pt_feat.numpy() - ort_feat)))
    dec_diff = float(np.max(np.abs(pt_logits.numpy() - ort_logits)))
    print(f"Parity check max abs diff: encoder={enc_diff:.2e}, decoder={dec_diff:.2e}")
    print(f"FP32 sizes: encoder={os.path.getsize(enc_fp32)/1e6:.2f}MB, decoder={os.path.getsize(dec_fp32)/1e6:.2f}MB")

    if args.quantize:
        from onnxruntime.quantization import quantize_dynamic, QuantType
        enc_q = os.path.join(args.out_dir, "hmer_encoder_int8.onnx")
        dec_q = os.path.join(args.out_dir, "hmer_decoder_int8.onnx")
        quantize_dynamic(enc_fp32, enc_q, weight_type=QuantType.QUInt8)
        quantize_dynamic(dec_fp32, dec_q, weight_type=QuantType.QUInt8)
        print(f"INT8 sizes: encoder={os.path.getsize(enc_q)/1e6:.2f}MB, decoder={os.path.getsize(dec_q)/1e6:.2f}MB")

    print("DONE!")


if __name__ == "__main__":
    main()
