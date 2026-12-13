# 开发版构建与发布

本地与 GitHub Actions 共用 [构建脚本](../tools/dev_build.py)。[DEV_BUILD_REQUEST.txt](../DEV_BUILD_REQUEST.txt) 是开发版本的唯一来源，格式为 `操作 X.Y.Z 请求编号`。版本号为 `vX.Y.Z-dev-<提交 SHA 前 12 位>`。基线不能回退，每次更改请求都要递增编号。

| 推送到 dev 的内容 | 结果 |
| --- | --- |
| 普通代码或文档，未改请求和发布说明 | 运行检查，保留当前下载 |
| 仅更新请求为 `verify` | 构建并验证 JAR，保存到本次 Actions 的产物 |
| 更新请求为 `publish` | 校验成功后替换固定预发布附件并同步说明 |
| 只改 `DEV_RELEASE_NOTES.md` | 更新公开说明，保留已有版本和附件 |

单独验证时不要改发布说明。正式发布开发包时，请将说明和新请求放在同一次推送中。后续请求已取代旧请求时，旧发布任务跳过上传。

## 本地操作

在包含最新 `origin/dev` 的干净工作区，使用 Python 3.11+、JDK 25 和 JDK 8。Windows 使用 `python`，Linux 可用 `python3`。

```sh
python tools/dev_build.py check
python tools/dev_build.py build
```

脚本检查开发基线，按清单验证 GTNH 依赖，在 Gradle 子进程中设置版本。只有文件名、`mcmod.info`、模组主类和版本常量一致的可玩包才会复制到 `dist/`。请使用本次命令输出的文件名和 SHA-256。

GitHub 上的[开发版下载](https://github.com/salieelinar/ElinarCurios/releases/tag/dev-build)固定为 `ElinarCurios-dev-build.jar`。查看附件显示名或包内版本可定位实际提交。Git 标签 `dev-build` 和下载页创建时间不能用来判断最新开发基线。
