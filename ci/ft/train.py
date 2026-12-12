# Affinage LoRA de Gemma 4 E4B sur les traductions de référence (noyau Kaggle, GPU). Paramètres dans params.json (même dossier que les données).
import json, os, subprocess, sys, time, traceback
LOG = open("/kaggle/working/log.txt", "a", buffering=1)
def log(*a):
    print(*a, flush=True); LOG.write(" ".join(str(x) for x in a) + "\n")
try:
    t0 = time.time()
    data_dir = next(os.path.join(r, "") for r, d, f in os.walk("/kaggle/input") if "train.jsonl" in f)
    P = json.load(open(os.path.join(data_dir, "params.json")))
    log("paramètres", P, "données", data_dir)
    subprocess.run("pip install -q --upgrade unsloth unsloth_zoo 2>&1 | tail -3", shell=True)
    log("installation", round(time.time() - t0), "s")
    import torch
    log("GPU", torch.cuda.get_device_name(0) if torch.cuda.is_available() else "aucun", torch.__version__)
    from unsloth import FastModel
    from unsloth.chat_templates import get_chat_template, train_on_responses_only
    model, tokenizer = FastModel.from_pretrained(P.get("base", "unsloth/gemma-4-E4B-it"), max_seq_length=P.get("seq", 4096), load_in_4bit=True, full_finetuning=False)
    model = FastModel.get_peft_model(model, finetune_vision_layers=False, finetune_language_layers=True, finetune_attention_modules=True,
                                     finetune_mlp_modules=True, r=P.get("r", 16), lora_alpha=P.get("alpha", 16), lora_dropout=0, bias="none", random_state=3407)
    try:
        tokenizer = get_chat_template(tokenizer, chat_template=P.get("template", "gemma-4"))
    except Exception as e:
        log("modèle de conversation natif conservé :", e)
    from datasets import load_dataset
    ds = load_dataset("json", data_files=os.path.join(data_dir, "train.jsonl"), split="train")
    if P.get("limit"): ds = ds.select(range(min(P["limit"], len(ds))))
    def fmt(ex):
        t = tokenizer.apply_chat_template(ex["messages"], tokenize=False)
        return {"text": t.removeprefix("<bos>")}
    ds = ds.map(fmt)
    log("exemple formaté (fin) :", ds[0]["text"][-400:])
    from trl import SFTTrainer, SFTConfig
    trainer = SFTTrainer(model=model, tokenizer=tokenizer, train_dataset=ds, args=SFTConfig(
        dataset_text_field="text", per_device_train_batch_size=1, gradient_accumulation_steps=P.get("accum", 8), warmup_steps=P.get("warmup", 10),
        num_train_epochs=P.get("epochs", 2), max_steps=P.get("max_steps", -1), learning_rate=P.get("lr", 1e-4), logging_steps=5, optim="adamw_8bit",
        weight_decay=0.01, lr_scheduler_type="linear", seed=3407, output_dir="/kaggle/tmp/outputs", report_to="none", max_seq_length=P.get("seq", 4096)))
    probe = tokenizer.apply_chat_template([{"role": "user", "content": "QQQ"}, {"role": "assistant", "content": "RRR"}], tokenize=False)
    log("gabarit :", repr(probe))
    ui = probe.index("QQQ"); ri = probe.index("RRR")
    inst = probe[:ui]; inst = inst[inst.rfind("<"):]
    resp = probe[ui + 3:ri]; resp = resp[resp.rfind("<"):]
    log("repères :", repr(inst), repr(resp))
    trainer = train_on_responses_only(trainer, instruction_part=inst, response_part=resp)
    st = trainer.train()
    log("entraînement", st)
    for h in trainer.state.log_history: log("journal", h)
    model.save_pretrained("/kaggle/working/lora"); tokenizer.save_pretrained("/kaggle/working/lora")
    # petit essai : la première demande, réponse du modèle affiné
    FastModel.for_inference(model)
    msgs = ds[0]["messages"][:2]
    inp = tokenizer.apply_chat_template(msgs, add_generation_prompt=True, return_tensors="pt", return_dict=True).to("cuda")
    out = model.generate(**inp, max_new_tokens=400, temperature=0.15, top_p=0.9, top_k=20)
    log("ESSAI :", tokenizer.decode(out[0][inp["input_ids"].shape[1]:], skip_special_tokens=True))
    log("RÉFÉRENCE :", ds[0]["messages"][2]["content"])
    log("fini en", round(time.time() - t0), "s")
except Exception:
    log("ÉCHEC", traceback.format_exc())
