# RedefineBilibili_LSPosed 项目约定

适用于本仓库所有代码和后续改动。

## 提交规范

- 完成一个功能（或一组自洽的改动）并通过验证后，及时提交，不要积压多个不相关的改动到同一次提交。
- 提交信息一律使用英文，并遵循 Conventional Commits 格式：`<type>(<scope>): <description>`。type 常用值：`feat`、`fix`、`refactor`、`perf`、`style`、`docs`、`test`、`build`、`chore`、`revert`。scope 可选，用于标注影响范围（如 `player`、`immersive`、`settings`）。
- 首行为祈使句、不超过 72 字符，概括本次改动；必要时空一行后在正文补充动机与影响，用 `-` 列表逐条说明。
- 破坏性变更在 type 后加 `!`（如 `feat!: ...`）或在正文以 `BREAKING CHANGE:` 段落说明。