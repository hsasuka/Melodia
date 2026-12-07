# LX 脚本来源记录

## Coconut 音源（原新星澜）

- 仓库：https://github.com/Miao-moe/Coconut-Music-Source（作为 submodule，不 fork）
- 固定 commit：`cf9294766d18c074dd7481ebcdffc8ba601b1cec`
- 本地目录：`lx-scripts/Coconut-Music-Source/`
- 版本：春·雨水
- 说明：由原 Stellarwave-Music-Source / 新星澜音乐源 v0.0.14 改版而来。原三方仓库已删除，以后以上游 Coconut 为准。
- 本地改动：以 `lx-scripts/coconut-melodia.patch` 保留，导入脚本前在 submodule 目录执行 `git apply ../coconut-melodia.patch`；改动只在成功返回直链前写 `window.__melodiaLastBackend = backend.name`，不改对外返回的 URL 字符串。

## gdstudio 音乐源

- 仓库：无；本地维护，不参与上游更新。
- 本地文件：`lx-scripts/gdstudio/gdstudio音乐源.js`
- 版本：1.0.1-melodia-2
- 说明：仓库内自行维护；无上游仓库，不使用 submodule。
- 本地改动：在成功返回直链前写 `window.__melodiaLastBackend = 'gdstudio'`，不改对外返回的 URL 字符串。

## 客户端约定

- `LxShim` 在解析完成后读取 `window.__melodiaLastBackend`，通过 `resolved` 消息回传宿主。
- 客户端不再根据请求 host 猜测后端，也不再维护 host→后端映射表。
- 这些脚本不打包进 APK，导入 LX 插件时再使用。
