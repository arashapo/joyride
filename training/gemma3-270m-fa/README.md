# Fine-tune Gemma 3 270M for Persian Joyride commands

This folder trains the **model weights**, not just the prompt. The output is a new `.litertlm` model that can be imported through Joyride's existing model picker. The Android app does not need a new sign-in flow and the model remains on-device after import.

## Dataset

- `raw.jsonl`: 97 Persian examples covering colloquial commands, questions, negation, ambiguous references, multi-target requests and non-command statements.
- Targets use the same JSON keys and enum labels consumed by `LocalModelAssistant`.
- The held-out split created by `litetune prepare` is not used for training; it is reserved for evaluation.

This is an initial seed dataset, not enough evidence to claim production-grade Persian understanding. Add reviewed examples from real ASR transcripts before treating the model as reliable. Never put phone numbers, message bodies, contact names or other private user data in the training set.

## Reproducible training (free-tier GPU where available)

Use a hosted notebook/runtime with a GPU if one is available at no cost. Availability and session limits depend on the provider; no paid API is required. The Gemma checkpoint is gated by its publisher, so the user must independently accept its model terms and authenticate to Hugging Face before downloading it.

Use Python 3.10–3.12 on an x86_64 Linux runtime:

```bash
python -m pip install --upgrade pip
python -m pip install litetune
sudo apt-get update && sudo apt-get install -y libvulkan1

litetune prepare \
  --data training/gemma3-270m-fa/raw.jsonl \
  --output-dir training/gemma3-270m-fa/prepared \
  --tokenizer google/gemma-3-270m-it \
  --context-length 512

litetune tune \
  --model google/gemma-3-270m-it \
  --data training/gemma3-270m-fa/prepared/train.jsonl \
  --output-dir training/gemma3-270m-fa/tuned \
  --method lora \
  --prompt-mode runtime_rendered

litetune convert litertlm \
  --model training/gemma3-270m-fa/tuned/model \
  --output-dir training/gemma3-270m-fa/artifacts \
  --recipe dynamic_wi8_afp32
```

Find the generated model:

```bash
find training/gemma3-270m-fa/artifacts -name '*.litertlm' -type f
```

Before using it, evaluate the converted artifact against the held-out examples. Use the exact model path printed by the convert command:

```bash
litetune verify \
  --model /path/to/generated-model.litertlm \
  --reference training/gemma3-270m-fa/tuned/model \
  --data training/gemma3-270m-fa/prepared/heldout.jsonl
```

Only promote the artifact if held-out results are acceptable and it preserves the required JSON format. Compare predictions for ACTION, QUESTION, NEGATED, AMBIGUOUS and UNKNOWN separately; a high overall score can hide dangerous false ACTION classifications. The Android app still enforces its own allowlist, confidence threshold, explicit confirmations and multi-step restrictions.

## Install in Joyride

1. Copy the verified `.litertlm` artifact to the phone.
2. In Joyride, use **انتخاب مدل هوش مصنوعی آفلاین** and select the new file.
3. Joyride validates and initializes the candidate before replacing the existing model. Keep the old model until the new one is tested on the phone.
4. Check colloquial Persian speech, negation, ambiguous references and false activations. The training evaluation does not replace real-device testing.

## Important limits

- This is LoRA fine-tuning of Gemma 3 270M IT, not training a new foundation model from scratch.
- The current dataset is synthetic and small. It is a starting point for measured iteration, not proof that the model understands arbitrary Persian conversation.
- Training, conversion and on-device inference are separate stages. A successful training run does not prove the exported file works on the phone.
- The project branch does not commit model weights or large generated artifacts. The user-supplied model remains separate from the APK.
