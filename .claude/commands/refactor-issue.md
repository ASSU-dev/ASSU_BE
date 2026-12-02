---
description: Create a GitHub refactor issue body using this repository's refactor issue template.
argument-hint: "<refactoring target summary>"
---

You are creating a refactor issue for this repository.

Use Korean.

Use the repository template at `.github/ISSUE_TEMPLATE/refactor.md`.

Input from the user:

```text
$ARGUMENTS
```

Output only the final issue content in Markdown.

Follow this exact structure:

```markdown
## 🔧 리팩토링 대상
> 리팩토링할 코드 또는 구조를 설명해주세요. (현재 문제점 포함)

## ✅ 작업 목록
- [ ] 작업 항목 1
- [ ] 작업 항목 2

## 📝 참고 사항
> 관련 문서, 참고 자료 등을 작성해주세요.
```

Rules:

- Keep the title suggestion separate at the top as `title: [REFACTOR] ...`.
- GitHub issue titles in this repo follow `[TYPE/#issue-number] description`, matching the commit convention — but the issue number is unknown until after creation. `gh issue create` prints the created issue's URL (e.g. `https://github.com/OWNER/REPO/issues/416`); extract the trailing number from that URL (e.g. `issue_number=$(basename "$issue_url")`) and immediately run `gh issue edit "$issue_number" --title "[REFACTOR/#$issue_number] ..."` so the number is never missing. Do not treat `<number>` as literal text — it must be the real number captured from the command output.
- Clearly describe what the current problem is and why refactoring is needed.
- Do not include unrelated feature additions in the refactor scope.
- Create the issue with `gh issue create --label ":recycle: refactor"`.
- Right after creating the issue, ask the user when it will be worked on: "이번 스프린트 / 다음 스프린트 / 나중에". Then run `.claude/scripts/sprint-add.sh "$issue_number" current|next|later` (see CLAUDE.md > 스프린트 운영). `later` adds it to the board without a sprint. Never skip this step.
- If there is no reference/attachment, write `- 없음`.
