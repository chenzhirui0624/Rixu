# 日序 1.4.0 · Android

个人使用的本地安卓应用。主应用包名为 `cn.rixu.daily`，版本号 10。最低 Android 8.0（API 26），编译和目标为 API 36。调试包追加 `.testbed`，两者数据隔离。

## 在本机重新构建

下文的命令从仓库根目录运行。发行页提供 APK 与选装语音包，复测用的个别历史版本、模拟器和本机测试材料需自行准备。

本次使用 JDK 21、Gradle 8.13、AGP 8.11.2、Kotlin 2.1.21。虚拟机字节码目标为 Java 17。使用项目内的 Gradle Wrapper，Android SDK 要安装平台 36 和 Build Tools 35.0.0。若使用 Android Studio，打开包含 settings.gradle 的项目根目录即可。

两份简体中文 MiSans 字体在构建时从[小米官方压缩包](https://hyperos.mi.com/font/zh/download/)读取，原始字形文件不在源码包里单独分发。默认读取 `~/.rixu-android/MiSans.zip`。也可设置环境变量 `RIXU_MISANS_ZIP`。请保留压缩包原名和内部路径。若上游更新，先核实来源和许可，再改变 app/fonts.gradle 中的摘要。现用 APK 保留 Regular、Demibold 的原始字节、授权 PDF 和署名。

```sh
export ANDROID_HOME="$HOME/Library/Android/sdk"
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export RIXU_MISANS_ZIP="$HOME/.rixu-android/MiSans.zip"
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
./gradlew --no-build-cache clean :app:assembleRelease
```

上面的 SDK 地址是常用路径。也可以指定自己的 SDK。首次使用 Wrapper 和下载依赖需要网络。编译结果位于 app/build/outputs/apk。构建不会下载模型或咨询任何个人资料。

## 签名与后续升级

正式版开启 R8 与资源压缩。app/build.gradle 从 `RIXU_SIGNING_DIR` 或本机默认的 `~/Library/Application Support/RixuSigning` 读取 rixu.p12 和 rixu.pass，别名为 rixu。没有签名配置时会产出 unsigned 包。签名私钥及其口令、API 密钥、真实用户数据均不在交付目录。请将本机签名材料安全保管并独立备份。以后覆盖安装要保持包名和签名不变，同时递增 versionCode。不要向任何第三方分享这些密钥。

已交付签名证书 SHA-256 为 `8bea00961c4032e144d1c8ded419ad83c3ef126e5dd3ff987f8d444d84281398`。

## 时间线和日常流程

- 今天页可切换时间线与清单。左右滑动一周日期条翻周，点某一天查看。随时是已有日期、未指定开始时间的事项。待安排用来收纳还未定日期的事。在现有待办上点时钟，可用原有的调整日期和冲突提示。
- 一句话安排支持打字或系统听写。首次听写会说明手机语音服务可能需要联网。设备不提供语音服务时，可改用键盘。语音结果和示例可以改字。本机整理使用中文日期、时长和事项规则，遇到含糊的表达要仔细核对。复杂描述可以选择模型中心的日程编排。确认发送后只发这一次的文字、手机时间与所选日期，不自动读取已有待办、工作附件或聊天记录。
- DayRibbon 负责周日期条、当前任务、日内分组及空档。SpokenDay 拆分口述，DayCopilot 限制远端返回的结构。DayArrange 先占用不可挪动的时间，按出发时间向前寻找准备时段，再分配灵活事项。自动排程默认 08:00 至 22:00，原话中的具体时段优先。没有空档时，保留在随时。重复任务首次排入时核对首日，后续某一天可以单独改。预览里确认后才提交整批，已修改的记录不会被批量撤销。
- Rituals 提供模板和手动编辑。Rhythm 管理单步与计时。步骤依附于待办，一个重复实例第一次单独修改时从规则中独立出来。完成当天的步骤不会改变以后的默认状态。专注保留了暂停和剩余时间，每步到点后需用户确认完成。提醒是否准时还取决于系统权限和省电设置。
- 在预览中点「整组改期」可移动这组日期下的事项，保留固定开始时间，并重新计算灵活事项的空档。编辑待办时可点「自动图标」选择图形和五种配色。计时页的保持亮屏仅对当前页面生效，暂停或离开后恢复系统设置。
- 今天的待办下方点「回顾」，或者从「昨日未完」点「一起改期」，可以把未完成的事项批量安排到另一日。CloseDay 负责预览，跳过计时和重复实例，在用户确认后重新检查时间和数据再保存，撤销也会先核对是否又有改动。
- 旧版任务、计时及偏好通过默认值向前迁移。新字段随加密备份一起导出，换机请使用 1.4.0 或更新版本。建议保留一份升级前的备份。模型凭据与另装的语音资源不打进备份。
- RhythmTest 覆盖日期、区间、例行步骤、计时、备份结构及模型返回校验。RhythmDeviceTest 仅在调试包运行，以模拟回复验证模型发送确认和数据范围。设备专测可传 `-e class cn.rixu.daily.RhythmDeviceTest`，另加 `-e rhythmShots yes` 在调试包的 files 目录写入测试画面。

## 代码位置

主要包位于 app/src/main/java/cn/rixu/daily。

- MainActivity、Routes、Paper 负责界面栈、五个底栏位置、颜色和排版。Today、Plans、Tasks、Diary、DailyTools 接入清单、目标、日记、速记、计时和检索。DayWidget 与 Reminders 对接桌面组件和系统提醒。
- Store、Models、Backup、Migration、Exchange 实现数据与换机。Room 存储记录，应用使用 Android Keystore 保护本机密钥，附件采用流式加密。独立密码备份使用 PBKDF2-HMAC-SHA256 和 Tink AES-GCM-HKDF Streaming。临时校验完成后提交，保留恢复前一版。完整备份和单项明文导出是两个入口。
- Learn、English、Words 负责播放、练习和词库。课程表在 assets/course.tsv。行测、申论、错题本和资料夹由 Civic、Exam、Essays、Mistakes、Resources 与 StudyFiles 处理。
- Meals、MealEditor、Nutrition、FoodChooser 负责能量与份量换算。食物原始值来自 [USDA SR Legacy](https://fdc.nal.usda.gov/download-datasets/)，按可食部的每 100 克能量使用。常见份量为可调整估算。
- Garden、WorldPlan、Footpath 和 PocketMap 共用同一组场景、交互点与障碍物。HomeWorld 和 WorldMenu 负责导航。Town、Journeys、Villagers 和 FestivalUi 管理小镇经济、风灯故事、邻居心愿、印章、关系与收藏。
- Geometry、Visibility、Landscapes、Sunlight、Smoothing、DisplayPulse、FramePacer 和 Outing 管理 OpenGL ES 3.0 的网格、光照、边缘平滑、画质与节奏。Kinetics 处理控制器、镜头和连续碰撞，AnimalMotion 处理转身、步态和脚掌落点。CatModel、CatPainter、Neighbors、Weather、SeaAir 和 Rod 绘制角色、同伴、天气和鱼竿。模型均在本机生成。进入家园才创建渲染界面，退出、退后台和打开不需要实时场景的菜单后停止连续绘制。
- Play、PlayArt、Arcade 和 Fishing 分离小游戏规则与绘制。TripLens 和 Postcards 只截取本应用的 GL 图层。花溪相册最多 36 张，每张以加密附件保存在本机。日记和相册可以共享同一份照片，删除相册记录不会移除日记引用。
- ModelDirectory、ApiSettings 和 ModelWire 在模型中心管理多个 HTTPS 接口。行测、申论、英语、宠物、工作助手和日程编排可以沿用默认接口、单独指定或关闭。截图和餐食要单独绑定支持图片的接口。旧版本三项设置在本机迁移，凭据不放入换机包。工作助手采用 Kotlin 实现的轻量工具循环。参考 [Pi Agent 的工具设计](https://github.com/earendil-works/pi/tree/main/packages/agent) 和 [DeepSeek 工具调用协议](https://api-docs.deepseek.com/zh-cn/guides/tool_calls/)。没有嵌入 Node 运行时或通用命令执行器。
- 底栏 AI 直接打开 ChatHome。ChatBubbles 处理消息、文件卡和确认操作，AssistantChat 串联附件、连续问答、临时文稿和可选对话记录。新开对话会关闭未另存的文件。最近问答只在内存里保留，点「保存这段对话」后，问答文字才写入本机记录，随备份迁移。对话最多 40 轮，最近 7 轮中最多 7,400 字作为后续上下文，不会重新执行历史动作。
- ChatLogic、ChatPages 和 ChatTables 支持本地摘要、按页定位、关键词、查重、按列分组、汇总和生成表格。发给模型前，文件和所附文字合计最多 36,000 字。可以指明 PDF 或 PPTX 页码，或者用引号搜索长文。长文节选会显示范围，换页或变更材料需要重新确认。模型收到的是确认过的文本，文件读写由本机完成。
- MissionPlanner 仅能查阅本次确认的材料、文件名及选择的清单。启用工具的模型每个任务最多 7 次请求、16 次工具调用。关闭工具时最多发送 2 次。原文件工坊的 OfficeAgent 保留独立的 6 轮上限。生成文稿、待办、文件计划和文字替换均返回供用户核对的方案。工作区不读取整个手机或自动把日记加入提示词。底栏对话中先生成本机临时文件，用户点保存后才写入自选位置。需要改动清单、打开其他应用或在文件夹中创建副本时，会显示对应操作。
- SharedWork 处理 Android 共享菜单中的文字、单份和多份文稿。必须有本次文件的临时读取权限并由用户确认接收。分享文字可作为材料进入工作助手，不会自动执行。SelectionWork、QuickWork 提供系统选中文字的操作入口和下拉快捷开关，CaptureText 只传送确认过的截图裁剪区域。
- WorkPage、WorkReview、WorkOutput、Workbench 负责选择材料、预览、跟进和核准。OfficeFiles、OfficeWriter、OfficeDeck、OfficePatch 实现 Office Open XML 读写。WorkStorage 对接系统文件选择器与 PDF。导出中间文件按次加密，最终另存文件为普通文件。需要长期保留的成品要另存。也可以将正文保存到速记。

- Mission、LocalMission、MissionSession 和 MissionPanel 负责 26 类动作、执行计划、暂停与撤回。StepOutputs 管理步骤间的成品，引用必须来自本次计划中更早的步骤。继续统计、排版或压缩前，按大小和摘要重新校验。WorkFlow 在用户主动保存后记录文本与步骤关系，流程不会获得先前授予的文件权限。外部应用的完成状态由用户在对应应用核对。
- PageService 在隔离进程中按页渲染 PDF。用户选择分析文件时，OfflinePdfText 调用 [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) 读取可选文字。使用只读描述符和固定大小的缓存，一次读取最多 120 页、20 万字。扫描件没有文字层时可将相关页面截图，使用自配的看图服务提取。ChatPreview 支持直接查看将要保存的 PDF。OfficePdfTable 负责跨页表头，PDF 导出时关闭可能导致小数点无法复制的上下文字形替换。
- StudyIndex 按页解压练习，ExerciseShelf、Papers、DataVisual、FigureInk 实现分组练习、计时套题及题图。WritingExport 处理申论练习导出。ClipLanding、ClipPlayer、Phrases、VoiceIndex 和 PhoneVoices 实现双语句库、听写订正与离线朗读。构建规则和复核方法见 [练习及语音数据](../tools/study/README.md)。
- SheetIntake、SheetImport 和 Sheets 可批量导入自备题库。每批最多 20,000 条。题库加密分块并在换机时随备份迁移。词典和可选语音包可以在新机重新启用。Tutor 只在你主动提问并确认后发送对应题目的材料。
- UsefulDesk 和 DeskKit 提供截止日倒排、跨时区会议、七类资料分析计算、算式便笺和文字整理。计划跳过周六、周日时没有接入调休表，跨时区换算遵循本机时区规则。

## 复测

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :app:connectedDebugAndroidTest
```

设备测试请使用空白测试模拟器，因为部分用例会临时更改独立调试包内的记录。Android 端的真闹钟用例需模拟器已允许调试包发送通知和设置精确闹钟。单独的 FolderTest 默认按条件跳过。若要跑它，在空白模拟器的 Documents 下新建 RixuSafetyQA，用调试版开启自动备份并选择此目录，然后通过 AndroidJUnitRunner 传入测试参数 testTreePassword 和匹配的临时测试密码。用例会验证并撤销这个专用目录的访问。不要用自己的日常备份目录。

app/src/workSamples/fixtures 全部是人为编写的测试材料，仅进入测试包。普通安装包不含这些样本。测试结果与已知范围见同级安装包目录中的《测试记录》。

### 学习和助手专项

使用没有个人内容的测试模拟器。工作助手测试会暂存测试包的模型设置、使用本机模拟接口，再恢复测试前的值。请勿使用日常设备执行这些调试命令。

```sh
runner=cn.rixu.daily.testbed.test/androidx.test.runner.AndroidJUnitRunner
adb shell mkdir -p /sdcard/Documents/RixuMissionQA54
adb shell am instrument -w -e class cn.rixu.daily.MissionDeviceTest#outputInPickedDirectory -e missionFolder yes -e qaFolder RixuMissionQA54 "$runner"
adb push Rixu-Speech-1.rxv /sdcard/Download/
adb shell am instrument -w -e class cn.rixu.daily.SpeechPackTest -e addon yes "$runner"
```

第一条专项只授权名为 RixuMissionQA54 的空目录，重复测试可换数字后缀。检查合并去重、统计新表、压缩成品、错误指纹拒绝和有选择地重新使用输出。第二条在语音包尚未安装时运行，通过系统文件选择器选刚复制的文件。检查完整导入、真实播放器、损坏替换、归档大小、移除与回退。其他材料导入的交互用例见 SheetDeviceTest。

### 对话助手专项

额外的文件选择测试使用源码包中的合成销售表。测试模拟器启动后，选择这份 CSV，出现另存对话框时选择一个新文件名。测试会检查原件不变、合计 477、去重合计 422、分组结果 241 和 181、压缩文件内容、另存校验以及模拟接口的请求范围。它不会发送真实的网络请求。

```sh
runner=cn.rixu.daily.testbed.test/androidx.test.runner.AndroidJUnitRunner
adb push tools/examples/Rixu-Chat-Demo.csv /sdcard/Download/
adb shell am instrument -w -e class 'cn.rixu.daily.ChatDeviceTest#systemPickReadMergeExportAndFollowUp' -e chatFiles yes "$runner"
```

### 家园专项测试

1.3.0 保持原有存档格式，升级时保留应用数据。摇杆与镜头分别跟踪手指，另一只手可以随时接管视角。打开地图选择一个地点时，后台会提前准备场景。点击“前往”才会记录抵达。中途取消会留在原处，真正到达时会再次检查作物成熟阶段、家具和镇上设施。

当设备持续降档、使用软件渲染或可用内存较少，且屏幕短边至少为当前绘制短边（下限 396 像素）的两倍时，拖动摇杆会改由家园的渲染线程绘制。抬手后恢复原生清晰度。每次按下只选择一次，手势取消时会清空速度和摇杆偏移。无法使用附加着色器的设备继续使用原生控件。两张贴图含多级缩小纹理共占约 427 KiB，只在可能用到的屏幕尺寸上创建。

自动寻路会在沿障碍拐弯处多保留 0.006 个场景单位的空间。每一步仍按原始轮廓检测，摇杆可进入额外留出的余量。RouteContinuityTest 覆盖从广场印台去钟楼的 6,000 次起步与变速，以及所有 864 对同场景交互点间的连续移动。TownFlowTest 还会固定外层页面的旧地点，检查地图关闭后能否继续到达广场并回答第一个问题。

风车菜园和风铃广场三处柜台的点击中心与停靠位置各自独立。柜台、货品和棚顶按整组管理遮挡，摆件网格也使用前景遮挡逻辑。counters 专项从每座柜台背后出发，检查绕行、抵达、打开对应面板、返回和反向取景。没有更改存档格式。

在 Android Studio 建好一台独立的测试模拟器，安装上面生成的两个调试包。先运行普通测试，再使用以下命令复测走路、转场、手势和相册。多个设备同时连接时请为每条 adb 命令指定测试设备序列号。

```sh
runner=cn.rixu.daily.testbed.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w -e class cn.rixu.daily.WalkTest#twoFingerTravel -e touch yes -e quality 2 "$runner"
adb shell am instrument -w -e class cn.rixu.daily.TownTouchTest#touchCatAndTour -e tour yes "$runner"
adb shell am instrument -w -e class cn.rixu.daily.TownTouchTest#cancelPinsThenRefreshCrops -e pins yes "$runner"
adb shell am instrument -w -e class cn.rixu.daily.WalkTest#compareVisibleTerrain -e compare yes -e blocks 2 -e quality 2 "$runner"
adb shell am instrument -w -e class cn.rixu.daily.WalkTest#approachEveryFixture -e walkAll yes "$runner"
adb shell am instrument -w -e class cn.rixu.daily.WalkTest#replayLightingAndHops -e hops 144 "$runner"
adb shell am instrument -w -e class cn.rixu.daily.WalkTest#approachEveryFixture -e borders yes "$runner"
adb shell am instrument -w -e class cn.rixu.daily.WalkTest#followGateRoutes -e gates yes "$runner"
adb shell am instrument -w -e class cn.rixu.daily.WalkTest#approachEveryFixture -e counters yes "$runner"
adb shell am instrument -w -e class cn.rixu.daily.WalkTest#approachEveryFixture -e orbit yes -e quality 2 "$runner"
adb shell am instrument -w -e class cn.rixu.daily.WalkTest#busyWalkAndPan -e quality 2 -e runMs 5850 "$runner"
adb shell am instrument -w -e class cn.rixu.daily.TownTouchTest "$runner"
adb shell am instrument -w -e class cn.rixu.daily.TownFlowTest "$runner"
adb logcat -d -s RixuQA:I
```

quality 取 0、1、2 时分别对应自适应、省电、流畅。忙碌测试通过连续移动并旋转镜头采样。报告给出 GL 绘制回调之间的间隔和进程 PSS。PSS 包含整个进程的共享内存分摊，不能单独推断 GPU 占用。后续在真实手机上复测需要记录驱动、屏幕刷新率和热状态。加上 `-e gallery yes` 可将测试画面保存到调试包的 files 目录。截图对时间有开销，应与正式帧间隔测试分开运行。

在硬件允许时会启用一次场景边缘平滑，最大颜色和深度缓冲合计约 12.4 MiB。软件渲染、低内存标记、省电模式、减少场景特效或内部分辨率降低时关闭边缘平滑。画质自动调整时保持安卓合成窗口的大小稳定。若内部渲染尺寸更小，用一次双线性采样将完整画面显示到窗口。地形和附带的天气网格按最近访问顺序缓存。12 个地点的网格合计 8,373,762 字节，硬件缓存预算为 8 MiB。低内存或省电模式缩为 3 MiB。地图预览沿用该预算，保留当前场景。角色、可变装饰、纹理、着色器、构建时缓冲及系统合成占用另计。省电模式降低了阴影分辨率，站立不动和退到后台会降低频率或暂停渲染。

使用 Python 3，可在安卓 11 模拟器上单独采集呈交时间。运行前安装两个调试包，保持屏幕已解锁、方向固定，并将 `emulator-5554` 换成专用模拟器序列号。该脚本只适合装有独立测试包的设备。

```sh
python3 tools/measure_frames.py --serial emulator-5554 --quality 2 --ms 5000 --out build/pan
python3 tools/motion_test.py --serial emulator-5554 --quality 2 --jobs 2 --duty 85 --span 3000 --out build/load
python3 tools/motion_test.py --serial emulator-5554 --quality 2 --jobs 2 --duty 85 --span 590 --sequence 7,6,4,11,9,10,3,8,5,2,1,0,7,6,7,4,2,9,10,4,7,11,4,0,7,6,1,3,7,5,11,0 --out build/hop
python3 tools/motion_test.py --out build/load --replay
```

输出的 CSV 逐个场景列出绘制回调和系统合成服务 SurfaceFlinger 报告的呈交时间。脚本从场景的 SurfaceView 收集时间戳并按测量起止时间过滤。若系统没有提供该层的有效时间戳，呈交列会留空。采样间隔应短于系统记录窗口，统计时单独看加载耗时和稳定行走耗时。模拟器的呈交帧间隔不能代表手机屏幕的刷新速度、发热或续航。

motion_test.py 每个场景写出一行，参数 span 以毫秒计。jobs 控制独立计算线程数，duty 是每 20 毫秒内计划用于计算的时间比例。实得 CPU 时间写在 TSV 末行。readyMs 含测试仓库提交、地图准备和轮询等待，prepareMs 只包括绘制线程装入网格等工作。控制台 Surface 总量覆盖第一次旅行请求至最后一次行走结束之间的全部可读合成时间戳。脚本通过测试仓库直接切换场景，跳过地图点选及预览。真实面板按键路径由 touchCatAndTour 单独记录。

正式包的触屏专项另用 tools/release_motion.py。在独立且仅包含测试数据的 Rixu26、Rixu30 或 Rixu36 模拟器里安装正式包和两个调试 APK，打开正式包的家园，选择橘帆海湾。确认屏幕左下方摇杆的实际中心像素位置。此测试会在正式包的游戏里行走一段距离，改变测试存档中的位置。参数 stick 传入横纵坐标，下面的数值适用于 Rixu30 的 1080 × 2340 竖屏设置。

```sh
python3 tools/release_motion.py --serial emulator-5558 --stick 195 1839 --jobs 2 --duty 85 --out build/retail
python3 tools/release_motion.py --out build/retail --replay
```

SignedInputTest 运行在测试进程，使用 Android UiAutomation 发送真实触屏事件序列，先分别测摇杆和镜头，再组合两种按下顺序与两种抬手顺序。CPU 负载在另一个进程产生，系统会按优先级调度，末行给出实际 CPU 时间。统计窗口从首次按下到双手操作结束，不含松开第一根手指后留下的短尾段。单手接续、镜头转角和实际位移在 WalkTest.twoFingerTravel 里另行断言。

调试参数 --ticker main 可回到界面线程触发绘制，--ticker separate 走独立的屏幕刷新回调。--uiDelay 29 会在测试进程内反复让界面线程休眠 29 毫秒，两次之间留出 13 毫秒。--palette off 和 --blocks 0 分别关闭角色合批和视野剔除便于比较。这些开关只用于调试。compareVisibleTerrain 在同一个绘制回调里固定时间、镜头和姿势并读取两次像素。ModelClearanceTest 覆盖静态取样和两名角色同时移动时的边界检查。

`borders` 在每个地点强制切换六次内部画幅，检查系统截图的中部及两侧。`orbit` 带着同行伙伴走到树旁、岸边等位置，记录六个视角。使用 `adb exec-out run-as cn.rixu.daily.testbed cat files/orbit_7.png > build/orbit_7.png` 查看海湾样例。截图和测速应分开。

`ClearanceTest` 读取实际模型的三角面，包含家具、各款庭院摆件和不同作物。它按腿部、躯干、跳起后的头部留出不同的空间，分层抽样检查。软草和发光粒子有单独处理。它不能证明每一帧都会完全没有交叠。`IslesTest` 从每个可行走网格检查返回入口的路径，并模拟恢复旧坐标。旧坐标被新物件占用时优先在附近落脚，找不到合适位置会回到该场景入口。

`CompanionCheck` 覆盖全部可走网格和互动点。伙伴会先找斜后方、顺路方向和其余可见位置。若只能沿转角靠近，按路径保留拐点。已经在画面里的伙伴仍按脚印跟随，窄路上会先让行。

暹罗猫使用完整和简化两份连续体表网格。Siamese 负责顶点蒙皮和绘制，CatSkeleton 与 AnimalMotion 计算关节、步态、尾巴和停步动作。资源内含 26 个关节，单顶点最多 4 个权重。单元测试按顶点与三角面直接读取模型，检查连接、法线、关节变形及地面接触。在 macOS 上可以选择复查非相邻三角面是否横向相交，依赖 Python 3、NumPy 和支持 C++17 的编译器。

```sh
RIXU_POSE_AUDIT=yes ./gradlew :app:testDebugUnitTest --rerun-tasks --tests cn.rixu.daily.SiameseTest
python3 -B tools/check_skin.py
```

此检查覆盖采样姿势的体表，不覆盖共面重叠、配饰和全部地图交互。用独立虚拟环境安装 tools/requirements-skin.txt 后，可执行 `python3 tools/sculpt_siamese.py build/siam` 重新生成两份模型，与应用内已有资源对比。工具不在手机上运行。

旧存档缺少的新字段使用默认值。恢复前，备份模块会检查位置编号、任务序号、同伴、照片及其附件，写入失败时保留原有记录。旧版应用无法读懂新增内容，换机请使用同版或更新的安装包。

## 资源

[MiSans](https://hyperos.mi.com/font/zh/download/)、[思源宋体](https://github.com/adobe-fonts/source-han-serif)、[霞鹜文楷](https://github.com/lxgw/LxgwWenKai)、[Tabler](https://github.com/tabler/tabler-icons)、[ECDICT](https://github.com/skywind3000/ECDICT) 的说明或许可随应用保留。英语语音用 [Kokoro](https://huggingface.co/hexgrad/Kokoro-82M) 离线合成。基础课用 AAC，双语句库用 Ogg Opus。应用不含合成模型。双语拓展例句由 [Tatoeba](https://tatoeba.org/en/terms_of_use) 社区贡献，经 [ManyThings](https://www.manythings.org/anki/) 整理，采用 [CC BY 2.0 France](https://creativecommons.org/licenses/by/2.0/fr/)。逐句署名在应用内及配套清单中。第三方条款及处理说明位于 assets/legal 与 assets/licenses。小猫、水彩画面、游戏造型和场景为本项目制作。猫咪呼噜、叶片、轻响、快门和水声共五个短音效由 Sound 生成并做了裁切与电平处理，位于 res/raw。家园音效默认关闭。
