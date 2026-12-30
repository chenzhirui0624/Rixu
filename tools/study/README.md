# 日序 1.3.0 练习与语音

构建 APK 可以直接使用 `app/src/main/assets` 中的文件，不必重新下载语料或运行语音模型。下述步骤供维护语料时使用。请在单独的工作目录运行，成品验收后再放回项目。安装包与扩展音频必须配套。手机上只校验并播放文件。

## 内容结构

- 行测拓展共 54,909 道按题型编写的练习，包含替换情境、数值、选项或图形规则的变式。数量关系 15,380，资料分析 15,000，判断推理中排列等推理题 10,080，图形推理 10,490，政治理论 1,501，常识判断 1,546，言语理解与表达 912。基础库另有 60 道。总数按可作答题目计，不代表独立知识点或真题数量。范围参考[中央机关及其直属机构 2026 年度考试录用公务员公共科目笔试考试大纲](https://www.forestry.gov.cn/c/www/gsgg/645383.jhtml)。资料索引见应用源码中的 `StudySources.kt`。
- 申论 `ink/` 包含 12 个主题，每个主题有 10 个模拟情境、50 道单情境题、5 道比较题和 1 道文章写作。共 672 道，加上原有 8 道。材料中的人物、地方和数据为练习设定，示例作答没有官方评分效力。
- 英语 `office/` 有 10 个主题，每组双人对话 10 句，总计 1,000 句。另有 24,710 组双语拓展例句。基础课程 `course.tsv` 与这些语料分开管理。
- `study.rxs` 是分块压缩的数据文件，`sentences.rxi` 用于英文、中文和说话人搜索。语句位置索引与语音槽位一一对应，改变句子顺序必须重做索引与语音配对。
- `talk.rxv` 内置 10,000 段音频，包括 1,000 句职场对话及 9,000 句拓展练习。另有 15,710 段放在 `Rixu-Speech-1.rxv`。两个文件都用 RXV1 头部与小端偏移表，未收录的位置用空段表示。每句是独立的 Ogg Opus 音频。手机按范围读取，语音扩展包无需解压。
- `voice.json` 记录两个文件的 SHA-256、版本、槽位数和条目数。导入时校验整个扩展包，校验完成前保留原有语音。内置学习资源不进入个人备份。

## 重建文字与题目

本次使用 Python 3.12 和 opencc-python-reimplemented 0.1.7。先把当前目录切到源码根目录，设置 `TOOL`，然后进入空白目录。命令使用 POSIX shell。

```sh
set -e
export TOOL="$PWD/tools/study"
export ASSET="$PWD/app/src/main/assets"
mkdir -p /tmp/rixu-study-check
cd /tmp/rixu-study-check
mkdir -p data report packed ingest
```

给 `ingest/cmn.zip` 提供[此双语归档](https://www.manythings.org/anki/cmn.zip)的同一快照。文件摘要为 `d606361aa7312dcdfb15ef4fc51cb1e7ed8bc2dc608a7b192626cd36e8403106`。上游更新后摘要可能变化。若使用其他快照，应先核对许可、筛选结果和署名，再有意识地发布新的语料版本。应用没有捆绑完整外部归档。

```sh
python3 -B "$TOOL/general_source.py"
python3 -B "$TOOL/workplace.py" data/situations.json
python3 -B "$TOOL/assemble_study.py" packed/study.rxs
for part in quantity tables figures reason authored writing
do
    python3 -B "$TOOL/prove_$part.py" packed/study.rxs
done
cmp "$ASSET/study.rxs" packed/study.rxs
cmp "$ASSET/sentences.rxi" report/sentences.rxi
```

本次独立重建匹配的 SHA-256 如下。

| 文件 | SHA-256 |
|---|---|
| study.rxs | da59d836bd103b877be547b2cfc9cae400334b430e3898adc320cd66b9589c04 |
| sentences.rxi | f023b3723a72578f2c43b2b69bc6972abd7e9ff46899cec57c2884c3dd489bfd |
| report/voices.json | 3f854f9e9c58ec002d5e3187b1295f663816cdb54e906df2f33843fd97c63521 |

生成后的题目检查包括从题干独立验算数量关系、重算表格题、枚举判断推理候选安排、验证图形候选、核对引用和材料映射、检查申论题目与作答的对应关系。自动检查无法评定每条陈述是否仍然有效，也不能代替对翻译质量、政策口径和作文质量的人工判断。

## 生成可选的语音资源

语音合成只在开发机上执行。本次主要依赖为 numpy 2.6.0、soundfile 0.14.0、kokoro-onnx 0.7.0、imageio-ffmpeg 0.8.2、onnxruntime 1.32.0。本机另有可用的英文发音前端。请将经核对的 `kokoro.onnx` 与 `voices.bin` 放在 `RX_VOICE_DIR` 指向的目录，来源见 [Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M) 和 [kokoro-onnx](https://github.com/thewh1teagle/kokoro-onnx)。本次模型摘要为 `7d5df8ecf7d4b1878015a32686053fd0eebe2bc377234608764cc0ef3636a6c5`，音色库摘要为 `bca610b8308e8d99f32e6fe4197e7ec01679264efed0cac9140fe9c29f1fbf7d`。对话使用 af_heart 和 am_michael 交替示范。完整合成需预留数 GB 空间。

```sh
export RX_VOICE_DIR="/path/to/voice-assets"
python3 -B "$TOOL/render_voice.py" core
python3 -B "$TOOL/render_voice.py" community
mkdir -p original compact
python3 -B "$TOOL/pack_talk.py" original 41350000
python3 -B "$TOOL/compact_voice.py" original compact
python3 -B "$TOOL/compare_voice.py" original compact
cp packed/study.rxs report/sentences.rxi compact/
python3 -B "$TOOL/prove_audio.py" compact --compact
```

先固定分组和槽位，下一步仅对内置的 9,000 条拓展例句从无损 PCM 重新编码。手机内对话仍使用初次合成的 18 kb/s 版本。复核包含每句位置、双语文本、讲者、可解码性、时长、非空波形、字符转换标记、出处、两包互补性和文件校验值。检查报告在 `report/voices-audited.json` 和 `report/拓展例句署名.tsv`。原始合成运行还可以用 `--test` 加上测试版语音样本，核对保存在测试包内的 24 条样本署名。重跑时，语音模型、系统库和 Ogg 序号都可能改变二进制结果，不应将新旧音频交叉使用。发布时一起更新两个语音文件、清单和署名。

## 双语句库来源

拓展句来自 [Tatoeba](https://tatoeba.org/) 社区的英文和中文贡献，依据 [CC BY 2.0 FR](https://creativecommons.org/licenses/by/2.0/fr/) 提供。源数据由 [ManyThings](https://www.manythings.org/anki/) 汇集。部分中文经繁简转换，应用中可点开句子署名查看原文链接和标记。随附表格保留每一对句子的两个编号和作者。练习分组、筛选与合成朗读由日序制作。未经单独授权的源站录音未被使用。
