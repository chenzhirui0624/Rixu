<p align="center">
  <img src="app/src/main/res/drawable-nodpi/cat.png" width="190" alt="睡在日程本上的暹罗猫栗子">
</p>
<h1 align="center">日序 · Rixu</h1>
<p align="center">一个可以养猫的 Android 日程本</p>
<p align="center">
  <a href="https://github.com/chenzhirui0624/Rixu/releases/latest/download/Rixu.apk"><b>下载最新版 APK</b></a> ·
  <a href="https://github.com/chenzhirui0624/Rixu/releases">版本记录与选装资源</a> ·
  <a href="docs/GUIDE.md">使用指南</a> ·
  <a href="docs/BUILD.md">构建说明</a>
</p>

下午四点有约，三点二十要出门。洗头、换衣服、收拾东西，还能留多久吃饭？把这几句话写进「说日程」，日序会从出门时间往前排。先看预览，改好再确认。中间空出来的一小时，可以留给自己，也可以带栗子去海边。

<p align="center">
  <img src="docs/screens/today.png" width="23%" alt="出门前的时间线">
  <img src="docs/screens/chat.png" width="23%" alt="对话式工作助手">
  <img src="docs/screens/english.png" width="23%" alt="职场英语精听">
  <img src="docs/screens/bay.png" width="23%" alt="橘帆海湾">
</p>

## 安装与更新

支持 Android 8.0 及以上。打开 [最新正式版](https://github.com/chenzhirui0624/Rixu/releases/latest)，在 Assets 中选择 **Rixu.apk**。手机浏览器下载后，按系统提示安装。GitHub 自动生成的 Source code 压缩包用于开发，手机安装只需要 APK。

更新前，先到「设置 → 备份与恢复」创建加密备份并另存到手机之外。使用同一签名的新版直接覆盖安装，保留原应用。安装冲突时先核对来源和签名，避免卸载导致数据丢失。每次发版提供 SHA-256 校验清单。

## 用日序过一天

| 场景 | 可以做什么 |
| --- | --- |
| 安排今天 | 本机倒排、查找空档、周表拖动改期、拆解目标、分步计时、桌面小组件 |
| 处理文件 | 在对话中添加文件，提取文字、汇总表格、去重、生成 Excel 或 PDF。[下载一份练习表](docs/Rixu-Chat-Demo.csv) |
| 每日英语 | 100 组职场对话，精听、听写、译写、角色对练和错句复习。内置离线词典，可扩展至 208,048 词条 |
| 备考 | 行测 54,969 道练习（含变式）、申论 680 道模拟练习，支持标记材料、错题回看和解析追问。练习材料不代表官方真题或评分标准 |
| 记录生活 | 写日记、加照片、把一句话转成待办，按份量估算餐食热量、记录体重和回顾一天 |
| 和栗子散步 | 逛 12 处场景，种菜、钓鱼、认识邻居、做任务和拍照。3D 家园需要 OpenGL ES 3.0 |

## 数据与可选服务

日程、日记、英语听写、查词、做题和基础表格统计可以离线使用。应用没有内置大语言模型。使用在线问答、改写和宠物聊天时，在「设置 → 模型与服务」填写自己的接口，按功能分配或关闭。照片估算需要支持图片的模型，结果仅供参考。系统听写可能联网。

模型服务由你选择，可能产生费用。处理文件前，请检查发送范围和服务商，机密文件建议仅在本机处理。换机时请手动迁移另存的文档、重新配置模型和扩展语音。**恢复会替换新机当前记录**，请先备份。

## 开发与反馈

使用 Kotlin、Jetpack Compose 和 Gradle Wrapper。[构建和测试](docs/BUILD.md) · [版本测试记录](docs/TESTS-1.4.0.md) · [发布流程](docs/RELEASING.md) · [反馈问题](https://github.com/chenzhirui0624/Rixu/issues)。提交问题前，请遮住个人资料，并删除密钥、备份、日记及客户文件。

## 许可

**源码公开，限非商用。** 日序的原创软件按 [PolyForm Noncommercial License 1.0.0](LICENSE.md) 提供。可以依许可学习、修改和分享。商业使用须另行取得许可。这项许可包含用途限制，不属于 OSI 定义的开放源代码许可。

字体、图标、词典、社区例句、依赖等第三方材料各自遵循原许可，详见 [NOTICE](NOTICE.md)。
