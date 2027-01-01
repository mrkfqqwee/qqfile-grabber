# QQ群文件抓取器（qqfile-grabber）

LSPosed 模块 + 独立 App：在 QQ 主进程里拉群文件列表，递归扫描整个群，按条件筛选后批量下载。
包名 `io.github.qqfilegrabber` · 作用域 `com.tencent.mobileqq` · 最低 Android 10（API 29）

## 当前版本
**v1.0.8**（versionCode 9）— 安装包：[QQ群文件抓取器-v1.0.8.apk](./QQ群文件抓取器-v1.0.8.apk)

## 功能
- 多选群聊：搜索、全选、反选、全不选、手动输入群号，记住上次勾选的群
- 文件筛选：7 大类勾选（全选/全不选/仅文档/仅音视频）/ 自定义后缀 / 空白后缀（无后缀）/ 排除后缀 / 文件名关键词 / 排除词 / 路径关键词 / 排除路径 / 上传者关键词 / 排除上传者 / 大小区间 / 最近 N 天 / 递归子目录
- 常用关键词、常用筛选预设（最多 10 套，点击套用、长按删除）、记住上次筛选条件
- 抓取控制：最多抓前 N 个、单次体积预算、下载顺序（默认/大到小/小到大/新到旧）、重复文件去重、并发 1~4、断点续传（.part + Range）
- 跳过已下载（fileId 台账）、下载/扫描 CSV 清单、最近抓取记录（最多 10 条）、实时日志
- 命中文件预览前 200 条、导出扫描清单、清空已下载记录

## 文档
- [使用说明.md](./使用说明.md)
- [验证记录.md](./验证记录.md)

## 源码结构
`module/` 为完整 Gradle 工程（Kotlin 2.2 / AGP 8.7 / compileSdk 35）：
- `app/src/main/java/io/github/qqfilegrabber/core/`：纯逻辑（筛选、扫描、批量群扫、下载队列、清单、草稿、常用词、排序/去重/预算、筛选预设、抓取记录）
- `app/src/main/java/io/github/qqfilegrabber/`：LSPosed 入口、0x6d8 列表 / 0x6d6_2 下载、本机 127.0.0.1 控制服务、界面
- `app/src/test/`：120 个 JVM 单元测试

本地构建：在 `module/local.properties` 写入 `sdk.dir=<你的 Android SDK 路径>`，然后

    cd module && ./gradlew :app:testDebugUnitTest :app:assembleRelease

（发布签名密钥未上传，缺省时自动用 debug 签名构建。）
