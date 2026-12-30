# 维护者发版

日序的正式包名是 `cn.rixu.daily`。保持正式证书不变，每次发布同时递增 `app/build.gradle` 中的 versionCode 和 versionName。不要复用已经公开的标签。签名私钥、密码和个人模型配置只留在受信设备。

## 在本地准备

从 main 开始，先执行 `git pull --ff-only` 和 `git fetch --tags`。按 [构建说明](BUILD.md) 配好 JDK、SDK、MiSans 压缩包和本地签名。按需修改功能、版本、发布说明及测试记录。检查暂存文件，提交本次变化。

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
python3 tools/prepare_release.py app/build/outputs/apk/release/app-release.apk
```

脚本核对正式证书、包名、版本、对齐及工作区，输出到 `release-artifacts/v版本号/`，保留固定下载名 Rixu.apk。需要附带语音时追加 `--speech /path/to/Rixu-Speech-1.rxv`。只有与当前语音索引匹配的文件才能通过。以后如语音包未更新，可在新版本说明中链接已有资源。

## 常规发布

1. 在本机使用已配置的 Git 账户执行 `git push origin main`。核对 GitHub 上的提交号与脚本输出相同。
2. 打开 [创建 Release](https://github.com/chenzhirui0624/Rixu/releases/new)，选择新标签 `v版本号`，目标选择已核对的提交。粘贴更新说明及备份提醒。上传 Rixu.apk、SHA256SUMS.txt、LICENSE.md、NOTICE.md 和选装包（若有）。正式版本设为 Latest，测试版标为 Pre-release。
3. 发布后通过 [固定下载地址](https://github.com/chenzhirui0624/Rixu/releases/latest/download/Rixu.apk) 重新下载，核对 SHA-256 和签名。请保留历史 Release 与源代码标签。只把正式签名包标为最新版。

## 仅有 GitHub 网页登录时

本仓库保留了一个可选的维护者手动工作流。该流程不构建、不签名、不执行导入的代码，也不会自动公开 APK。

1. 基于刚更新的 origin/main 创建一个经过核对的本地提交，使用上面的准备命令并加 `--bundle`。该方式不允许变更 .github 文件。
2. 在 GitHub 新建对应版本的发行草稿。将临时 Rixu-source.bundle 上传到草稿中，保存草稿，暂不发布。
3. 在 Actions 中运行 Import reviewed source from a release draft，选择 main，输入草稿标签与准备脚本输出的临时导入包 SHA-256。只有仓库所有者可以执行。工作流只允许导入基于当前 main 的一个快进提交。
4. 确认远端与本地的提交号相同。移除草稿中的临时 bundle。按常规流程核对新标签，上传正式附件并发布。若 main 已变化，先同步并重新核对，避免强制推送。

