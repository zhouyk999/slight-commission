# 轻应用集合

两个零第三方依赖的轻量 Android 应用，纯原生 Java 实现，无网络、无后台常驻。

## 应用

| 应用 | 包名 | 说明 | APK |
|---|---|---|---|
| 轻待办 | `com.lighttodo.app` | 快速新建待办，可选截止时间与重复周期，到点通知提醒 | `apks/轻待办-v1.0.apk` |
| 轻资料库 | `com.docvault.app` | 文件分类归档、空间管理、图片/文本/PDF/Office 预览 | `apks/轻资料库-v1.0.apk` |

### 轻待办
- 一键新建无时限待办；可选截止时间（日期 + 时间），逾期标红
- 重复周期：不重复 / 每天 / 每周 / 每月 / 每 N 天；完成后自动顺延
- 系统通知提醒；筛选：全部 / 今天 / 已完成
- 本地 JSON 持久化，无账号、无联网

### 轻资料库
- SAF 多选导入，文件副本存入 App 私有目录（单文件上限 100 MB）
- 文件夹式空间树，任意层级；新建 / 重命名 / 递归删除 / 跨空间移动 / 搜索
- 预览：图片（双击/双指放大）、文本、PDF（按屏幕密度高清渲染 + 翻页）、Office（docx/xlsx/pptx 文字提取）
- 「其他应用打开」交给浏览器 / WPS 查看原版排版
- 一级目录侧边栏快速跳转；JSON 损坏容错、环形引用防护

## 构建

环境：JDK 17 + Android SDK（platform 34 / build-tools 34.0.0），Gradle 8.7。

```bash
# 每个项目根目录放 local.properties，内容示例：
# sdk.dir=D\:\\Android\\Sdk

cd LightTodo && ./gradlew assembleRelease
cd DocVault  && ./gradlew assembleRelease
```

产物为未签名 APK：`app/build/outputs/apk/release/app-release-unsigned.apk`。
需自行用 `zipalign` + `apksigner` 签名后才能安装。

## 技术约束
- minSdk 21 / targetSdk 34
- 零第三方依赖，无 INTERNET 权限
- 数据存于 App 私有目录，覆盖安装（签名相同）时自动保留；卸载会清空
