# ElinarCurios 维护约定

Codex 负责代码、资源、构建和 Git 操作。Gemini 只读扫描和提出建议，不写文件、不运行会修改工作区的命令，不提交或发布。仓库所有者决定功能方向和发布时机。

## 开始工作

- 上游是 `salieelinar/ElinarCurios`。默认分支 `main` 用于正式版，开发从 `origin/dev` 开始。用 `git rev-parse --show-toplevel`、`git remote -v`、`git worktree list` 和 `git status -sb` 核实目录和改动。
- 在主工作区执行 `git fetch --no-tags origin`。本地 `dev` 干净且只落后时执行 `git merge --ff-only origin/dev`。遇到未提交改动、分叉或冲突，先检查并保留双方工作，禁止覆盖式同步。
- 短任务可直接在同步后的 `dev` 做。并行任务用 `git worktree add -b <分支> <独立目录> origin/dev`。不要在 `build/`、`dist/` 或旧备份里另建开发仓库。合并后确认分支已包含、工作区干净且本地素材已保存，再回收临时工作区。
- 先阅读 [开发指南](DEV_GUIDE.md) 中对应模块的兼容性说明。保留 Java 8 语法，注意 GTNH 2.9.2 和 2.9.0 兼容性。只暂存本次修改，勿提交个人配置、素材原稿和生成的包。

## 构建与同步

- 开发版本只读 `DEV_BUILD_REQUEST.txt`。禁止手填开发版 `VERSION`、沿用旧标签或按文件时间选择 JAR。修改中可以运行 `compileJava` 和专项测试，打包前先提交并检查工作区。
- 运行 `python tools/dev_build.py check` 和 `python tools/dev_build.py build`。只交付本次验证通过的 `dist/ElinarCurios-<版本>.jar`，记录提交、版本和 SHA-256。
- 推送前再次获取远端，检查差异和祖先关系。不要强推。推送后核对远端提交和 Actions 结果。验证用 `verify`，仅在获得发布授权后使用 `publish` 或更新公开发布说明。详见 [开发版发布](.github/dev-build.md)。
- 正式版单独从 `main` 对应的版本标签构建。固定预发布页的 `dev-build` 标签不代表最新开发提交。
