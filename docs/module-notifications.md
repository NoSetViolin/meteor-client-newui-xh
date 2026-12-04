# 模块切换通知

模块切换反馈通过右下角圆角卡片显示，不再向聊天栏写入 `Toggled … on/off`。快捷键、单模块切换命令、模块列表点击和详情页开关共用 `Module.sendToggledMsg()`。显式 `.toggle <module> on/off` 仅在状态实际改变时提醒；配置恢复和模块内部的自动启停保持静默。

卡片跟随 UI 深色/浅色模式，使用深色或浅色半透明底，遮罩 Alpha 均为 198/255（由 220 降低 10%），背景通过四分之一分辨率的模糊链采样。卡片后方添加 7px 柔和阴影，阴影 Alpha 在深色模式为 110/255、浅色模式为 55/255，向下偏移 2px。标题为 `Module`，正文为模块名及 `Enabled` / `Disabled`。启用显示青绿色勾选图标，停用显示黄色警告图标；浅色模式使用深色文字，并加深图标和进度条以保持对比度。

- 每条通知独立显示 1.5 秒，包含 180ms 入场和 220ms 退场。
- 进度条按单调时钟计算剩余时间，从满逐渐缩短至零，不依赖游戏 tick 或帧率。
- 最新通知在最下方滑入，已有通知平滑上移；重复切换保留每次发生时的状态。
- 卡片贴右下角，保留 18px 边距，基础高度 58px、圆角半径 18px、间距 8px；高分辨率下按窗口高度缩放，并乘以 UI 设置的 100% / 125% 比例。卡片、文字、图标、进度条、边距及阴影同步缩放。
- 每帧读取当前主题和 UI 尺寸，已显示的通知也立即跟随设置变化，不重置 1.5 秒计时。
- 长名称按实际字体宽度省略，支持现有中文回退字体。队列上限为 32，超出屏幕高度时优先保留最新通知。
- 通知位于原生界面和 Meteor 菜单之上；F1 隐藏 HUD 时暂不绘制，计时继续。
- 复用现有全局及单模块反馈偏好，保留 `chat-feedback` / `chatFeedback` 配置键以兼容已有配置。模块详情页显示名称改为 `Toggle notifications`。
- 遵守 `ui-animations` 和 `ui-effects` 设置。空队列不参与额外绘制，结束后释放通知专用模糊纹理。

实现位于 `gui/renderer/ModuleToggleNotifications.java`，由 `GuiRendererMixin` 在 GUI 绘制末尾调用。通知不依赖 HUD 模块开关。

## 验证

构建：

```powershell
.\gradlew.bat build --offline
```

真实客户端回归检查：

```powershell
.\tools\check-module-notifications.ps1 `
    -MinecraftHome '<已安装 Minecraft 根目录>' `
    -Version '<完整 Fabric 版本目录名>' `
    -JavaHome '<Java 25 或更高版本目录>'
```

脚本需要与当前项目匹配的 Minecraft/Fabric 版本，以及版本 `mods` 目录中的完整 Fabric API。它使用本地依赖和当前构建 jar，在 `build/module-notifications-check/<独立编号>/run` 中创建独立测试世界，不修改日常游戏目录。

脚本返回进程 ID、测试目录和日志路径。检查结束后客户端自动退出；成功日志包含 `NOTIFICATIONS_CHECK ALL_PASS`。测试覆盖实际启停、进度变化、多条堆叠、自动过期、模糊资源释放、反馈开关、详情页开关、关闭动画与特效、小窗口、中文长名称和突发队列上限，以及深色/浅色 × 100%/125% 四种组合。测试会在同一组通知显示期间连续切换主题和尺寸，验证宽度、堆叠间距、右下角定位及原始过期时间；截图保存到测试目录中的 `screenshots`。
