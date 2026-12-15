"""Adım 9-10: 4-bit QLoRA ince ayar + test değerlendirmesi (rapor 3.7.4 / 3.7.5).

Çalıştırma (GPU'lu bilgisayarda):
  python llm_train.py --model Qwen/Qwen3.5-2B --out models/qwen
  python llm_train.py --model meta-llama/Llama-3.2-3B-Instruct --out models/llama
  python llm_train.py --model ... --eval-only            # ince ayarsız (zero-shot) ölçüm
Eşit şartlar: aynı veri, aynı istem, aynı LoRA/eğitim ayarları, aynı tohum. Sonuç: <out>/results.json
"""
import argparse
import json
import time
from pathlib import Path

import torch
from peft import LoraConfig, PeftModel, get_peft_model, prepare_model_for_kbit_training
from transformers import (AutoModelForCausalLM, AutoTokenizer, BitsAndBytesConfig, Trainer, TrainingArguments,
                          set_seed)

from llm_common import filter_metrics, messages, parse, tag_metrics, target

ap = argparse.ArgumentParser()
ap.add_argument("--model", required=True)
ap.add_argument("--out", default="models/llm")
ap.add_argument("--epochs", type=float, default=3)
ap.add_argument("--lr", type=float, default=2e-4)
ap.add_argument("--max-len", type=int, default=640)
ap.add_argument("--rank", type=int, default=16)
ap.add_argument("--eval-only", action="store_true")
ap.add_argument("--seed", type=int, default=42)
args = ap.parse_args()
set_seed(args.seed)
load = lambda p: [json.loads(l) for l in open(p, encoding="utf-8")]
train, val, test = (load(f"llm_data/{s}.jsonl") for s in ("train", "val", "test"))

tok = AutoTokenizer.from_pretrained(args.model)
tok.pad_token = tok.pad_token or tok.eos_token
bnb = BitsAndBytesConfig(load_in_4bit=True, bnb_4bit_quant_type="nf4", bnb_4bit_use_double_quant=True,
                         bnb_4bit_compute_dtype=torch.bfloat16)
model = AutoModelForCausalLM.from_pretrained(args.model, quantization_config=bnb, device_map={"": 0},
                                             torch_dtype=torch.bfloat16)


def prompt_text(r):
    kw = {"enable_thinking": False} if "qwen" in args.model.lower() else {}
    return tok.apply_chat_template(messages(r), tokenize=False, add_generation_prompt=True, **kw)


def encode(r):
    p = tok(prompt_text(r), add_special_tokens=False)["input_ids"]
    a = tok(target(r) + tok.eos_token, add_special_tokens=False)["input_ids"]
    ids = (p + a)[:args.max_len]
    return {"input_ids": ids, "labels": ([-100] * len(p) + a)[:args.max_len]}   # sadece cevaptan öğren


def collate(batch):
    n = max(len(b["input_ids"]) for b in batch)
    pad = lambda xs, v: [x + [v] * (n - len(x)) for x in xs]
    return {"input_ids": torch.tensor(pad([b["input_ids"] for b in batch], tok.pad_token_id)),
            "labels": torch.tensor(pad([b["labels"] for b in batch], -100)),
            "attention_mask": torch.tensor(pad([[1] * len(b["input_ids"]) for b in batch], 0))}


if not args.eval_only:
    model = prepare_model_for_kbit_training(model, use_gradient_checkpointing=True)
    model = get_peft_model(model, LoraConfig(r=args.rank, lora_alpha=2 * args.rank, lora_dropout=0.05,
                                             target_modules="all-linear", task_type="CAUSAL_LM"))
    model.print_trainable_parameters()
    targs = TrainingArguments(output_dir=args.out, num_train_epochs=args.epochs, learning_rate=args.lr,
                              per_device_train_batch_size=1, gradient_accumulation_steps=16, per_device_eval_batch_size=1,
                              eval_strategy="epoch", save_strategy="epoch", load_best_model_at_end=True,
                              metric_for_best_model="eval_loss", save_total_limit=1, bf16=True, logging_steps=10,
                              lr_scheduler_type="cosine", warmup_ratio=0.05, report_to=[], seed=args.seed,
                              remove_unused_columns=False)
    t0 = time.time()
    Trainer(model=model, args=targs, train_dataset=[encode(r) for r in train], eval_dataset=[encode(r) for r in val],
            data_collator=collate).train()
    train_min = (time.time() - t0) / 60
    model.save_pretrained(f"{args.out}/adapter")
    tok.save_pretrained(f"{args.out}/adapter")
else:
    train_min = 0.0

# ---------- test: sadece elle yazılan 100 örnek ----------
model.eval()
outs, lat = [], []
for r in test:
    ids = tok(prompt_text(r), return_tensors="pt", add_special_tokens=False).to(model.device)
    t0 = time.time()
    with torch.no_grad():
        g = model.generate(**ids, max_new_tokens=160, do_sample=False, pad_token_id=tok.pad_token_id)
    lat.append(time.time() - t0)
    outs.append(tok.decode(g[0, ids["input_ids"].shape[1]:], skip_special_tokens=True))
F = [(parse(o), r["output"]) for o, r in zip(outs, test) if r["task"] == "filter"]
G = [(parse(o), r["output"]) for o, r in zip(outs, test) if r["task"] == "tag"]
res = {"model": args.model, "fine_tuned": not args.eval_only, "train_minutes": round(train_min, 1),
       "gpu_mem_peak_gb": round(torch.cuda.max_memory_allocated() / 2**30, 2),
       "latency_s_mean": round(sum(lat) / len(lat), 2), "latency_s_max": round(max(lat), 2),
       "filter": filter_metrics(*zip(*F)), "tag": tag_metrics(*zip(*G))}
Path(args.out).mkdir(parents=True, exist_ok=True)
name = "results_zeroshot.json" if args.eval_only else "results.json"
json.dump(res, open(f"{args.out}/{name}", "w"), indent=1, ensure_ascii=False)
json.dump([{"in": r.get("message") or r["name"], "out": o} for r, o in zip(test, outs)],
          open(f"{args.out}/{name.replace('results', 'outputs')}", "w"), indent=1, ensure_ascii=False)
print(json.dumps(res, indent=1, ensure_ascii=False))
