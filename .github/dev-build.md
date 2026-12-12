# 开发版发布

在 `dev` 分支提交 `DEV_RELEASE_NOTES.md`，GitHub Actions 就会同步固定 `dev-build` Release 的说明。

发布新包时，同一批提交更新说明和 `DEV_BUILD_REQUEST.txt`。写入 `publish 1.0.4 21`，其中 `1.0.4` 是版本基号，`21` 是示例中的请求编号，每次发起新请求时递增。用 `verify 1.0.4 20` 可以仅进行构建验证，JAR 可在对应 Actions 运行的产物中下载。

自动构建取触发提交的前 12 位 SHA 作为版本后缀。通过验证后，发布附件固定为 `ElinarCurios-dev-build.jar`。
