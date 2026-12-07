# Question Document YAML Format

A question document is a YAML file that describes an exam paper, quiz, or similar set of
questions. It can contain regular questions, vignette (clinical scenario) groups, or a mix
of both.

## Document structure

```yaml
identifier: some-uuid
type: exam_paper

metadata:
  title: Final Examination
  topic: CMED2006 Health Psychology
  publisher: Example University
  date: 2025-2026
  time_limit: 90m

settings:
  randomize_order: true

questions:
  - id: q1
    prompt: "Question text here."
    marks: 5
  - id: q2
    prompt: "Another question."
    options:
      a: Option one
      b: Option two
      c: Option three
      d: Option four
    answer: b
    marks: 1
  - vignette: "A 65-year-old patient with hypertension…"
    questions:
      - prompt: "What is the most likely cause?"
        options:
          a: Answer A
          b: Answer B
        answer: a
      - prompt: "Which dietary advice?"
        answer: a
```

All top-level keys except `questions` and `metadata` are optional. The `questions` list is
required and must contain at least one entry.

## Top-level fields

| Field        | Type   | Required | Description                                              |
|--------------|--------|----------|----------------------------------------------------------|
| `identifier` | string | no       | Stable external ID (e.g. a UUID) for this document.     |
| `type`       | string | no       | Paper type, e.g. `exam_paper`, `quiz`. Defaults to `question_paper`. |
| `metadata`   | map    | no       | Document metadata. See below.                            |
| `settings`   | map    | no       | Document-level settings. See below.                      |
| `questions`  | list   | **yes**  | List of question entries. Each entry is either a regular question or an inline vignette group. |

## Metadata

```yaml
metadata:
  title: Final Examination
  topic: CMED2006 Health Psychology
  publisher: Example University
  date: 2025-2026
  time_limit: 90m
```

| Field        | Type   | Description                                             |
|--------------|--------|---------------------------------------------------------|
| `title`      | string | Display title. Falls back to the file name if omitted.  |
| `topic`      | string | Topic label shown in the UI.                            |
| `publisher`  | string | Publishing body (university, exam board, etc.).         |
| `date`       | string | Academic year or exam date, free text.                   |
| `time_limit` | string | Time limit for practice mode, e.g. `90m`, `1h30m`, `5400` (seconds). |

All fields are optional.

## Settings

```yaml
settings:
  randomize_order: true
```

| Field             | Type    | Default | Description                                  |
|-------------------|---------|---------|----------------------------------------------|
| `randomize_order` | boolean | `false` | Shuffle question order in practice mode. Vignette groups are shuffled as whole units; their internal question order is preserved. |

## Question entry

Every entry in the `questions` list is either a **regular question** or an **inline vignette
group**. The parser distinguishes them by checking for the presence of both a `vignette` key
and a nested `questions` key on the same mapping.

### Regular question

```yaml
questions:
  - id: q1
    prompt: "Define classical conditioning."
    marks: 2
    answer: |
      A learning process where a neutral stimulus
      becomes associated with a response.
```

| Field    | Type          | Required | Description                                                    |
|----------|---------------|----------|---------------------------------------------------------------|
| `id`     | string        | no       | Question identifier. Auto-generated (`q1`, `q2`, …) when omitted. |
| `prompt` | string        | **yes**  | Question text. Supports Markdown and YAML block scalars (`\|`). |
| `marks`  | int           | no       | Total marks for a non-part question. For questions with `parts`, total marks are summed from parts. |
| `parts`  | list         | no       | Sub-parts of a question. See below.                           |
| `options`| map<string,string> | no | Multiple-choice options. Keyed by `a`, `b`, `c`, … |
| `answer` | string or list | no      | Correct answer. See "Answer" below.                           |

### Multiple-choice options

When `options` is present the question is treated as multiple-choice.

```yaml
questions:
  - prompt: "Which transporter moves fructose in the intestine?"
    options:
      a: GLUT4.
      b: GLUT3.
      c: GLUT1.
      d: GLUT5.
    answer: d
    marks: 1
```

Option keys are single characters or short strings rendered as labels. Option values are the
display text.

### Parts (sub-questions)

A question can have one or more parts, each with its own prompt and marks.

```yaml
questions:
  - id: q1
    prompt: "Discuss the pathophysiology."
    parts:
      - prompt: "Mechanism of injury."
        marks: 3
      - prompt: "Complications."
        marks: 2
```

When `parts` is present, the question's `marks` field is ignored and the total is the sum of
all part marks.

### Answer

The `answer` field supports two forms:

**Single answer (string):**

```yaml
answer: b
```

or a free-text answer:

```yaml
answer: |
  A learning process where a neutral stimulus
  becomes associated with a response.
```

**Multiple correct answers (list):**

Use a YAML sequence to mark more than one correct option. This is common in
"select all that apply" multiple-choice questions.

```yaml
questions:
  - prompt: "Select all correct statements."
    options:
      a: Statement A
      b: Statement B
      c: Statement C
      d: Statement D
    answer:
      - a
      - c
    marks: 2
```

In the practice UI, multiple correct answers are shown with a toggle-select interface
(`ChoiceOptionRow` with checkmarks). A free-text answer that spans multiple lines uses the
YAML block scalar (`|`).

## Inline vignette group

A vignette group is a question entry that has **both** a `vignette` key and a nested
`questions` key. It groups several questions under a shared clinical scenario.

```yaml
questions:
  - id: hyperkalemia-case
    vignette: |
      A 65-year-old patient with hypertension is started on spironolactone.
      Labs show K+ 5.2 mmol/L.
    questions:
      - prompt: "What is the most likely cause?"
        options:
          a: Spironolactone-induced hyperkalemia
          b: Renal failure
          c: High dietary potassium
        answer: a
      - prompt: "Which dietary advice should be given?"
        options:
          a: Avoid potassium-rich foods
          b: Increase potassium intake
          c: No dietary changes needed
        answer: a
```

| Field        | Type          | Required | Description                                                    |
|--------------|---------------|----------|---------------------------------------------------------------|
| `id`         | string        | no       | Vignette group identifier. Auto-generated as `v1`, `v2`, … when omitted. |
| `vignette`   | string        | **yes**  | Scenario text (Markdown / block scalar supported).            |
| `questions`  | list          | **yes**  | Questions belonging to this vignette. Each entry follows the regular question format above. |

### Mixed content

Regular questions and vignette groups can coexist in the same `questions` list:

```yaml
questions:
  - prompt: "Top-level question 1."
  - vignette: "Clinical scenario"
    questions:
      - prompt: "Vignette question 1."
  - prompt: "Top-level question 2."
```

Auto-generated question IDs use a global position counter across all questions (top-level
and vignette), so `q1`, `q2`, `q3` … are unique even when mixed with explicit IDs.

### Vignette auto-IDs

When a vignette group has no explicit `id`, it is auto-generated as `v1`, `v2`, `v3`, …
based on its position among vignette groups (not among all question entries).

## Auto-ID generation

If a question or vignette group omits its `id`, the parser generates one:

- **Questions**: `q1`, `q2`, `q3`, … using a global position counter across all questions
  (top-level + vignette). If the preferred base collides with an already-used ID, a suffix
  is appended: `q1-2`, `q1-3`, …
- **Vignettes**: `v1`, `v2`, `v3`, … using the index among vignette groups.

Explicit IDs are collected first, so auto-generated IDs never collide with them.

## Prompt / text formatting

- Markdown is supported inside `prompt`, `vignette`, option values, and part prompts.
- YAML block scalars (`|`) preserve line breaks; single newlines are folded into spaces,
  blank lines become paragraph breaks.
- Indentation inside a block scalar is preserved relative to the first non-blank line.

## Validation rules

The parser rejects documents with:

- An empty or missing `questions` list.
- A question with no `prompt` (or a vignette question with no `prompt`).
- A vignette group with no `vignette` text or an empty nested `questions` list.
- Duplicate question IDs (across all regular and vignette questions in the document).
