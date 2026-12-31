# OpenAugustus Geist

OpenAugustus Geist 是基于 **Augustus b4.23.3** 的 Minecraft **1.8.9** 独立客户端，包含去混淆恢复、安全加固、渲染与配置修复，以及自定义 HUD、武器模型等功能。它不是 Forge/Fabric 模组，不要放入 `mods` 文件夹；客户端需要 **Java 8**。

- 预构建版本请从 [Releases](https://github.com/hao016-debug/openaugustus-b4.23.3/releases) 下载。
- 从源码构建需要带 JavaFX 的 JDK 8 与 Maven 3，产物为 `target/openaugustus-1.0.0-shaded.jar`。

## MCP 使用

客户端启动后会在本机运行一个仅监听 `127.0.0.1` 的 HTTP Bridge，用于读取模块参数、生成修改计划并事务性调参。仓库只包含这个 Java Bridge；使用 Codex 或其他 MCP 客户端时，需要通过适配器连接它。

### 启动与鉴权

启动后会自动生成 `<游戏目录>/augustus/mcp/bridge.json`，其中包含当前 `url`（默认 `http://127.0.0.1:47621`）、随机 `token`、客户端 PID 与 `writes_enabled` 状态；客户端正常退出时会删除该文件。

Bridge 默认只读。需要修改、开关模块或保存设置时，手动创建 `<游戏目录>/augustus/mcp/config.properties` 并重启客户端：

```properties
port=47621
writes_enabled=true
```

也支持环境变量 `OA_MCP_PORT`、`OA_MCP_WRITES_ENABLED`，以及 JVM 参数 `-Daugustus.mcp.port=...`、`-Daugustus.mcp.writesEnabled=...` 覆盖配置。

所有请求都必须携带 `bridge.json` 中的令牌：

```http
Authorization: Bearer <token>
```

### HTTP 接口

| 方法 | 路径 | 作用 |
| --- | --- | --- |
| GET | `/v1/health` | 查看服务与 `writes_enabled` 状态 |
| GET | `/v1/modules?category=ALL&query=` | 搜索模块并获取 `module_id` |
| GET | `/v1/module/schema?module_id=...` | 读取完整参数 Schema 与 `state_revision` |
| POST | `/v1/patch/plan` | 基于 `base_revision` 生成修改计划 |
| POST | `/v1/patch/commit` | 提交 `plan_id`，按事务写入 |
| POST | `/v1/module/enabled` | 开关指定模块 |
| POST | `/v1/save/settings` | 保存当前设置到 `augustus/settings/Modules_Settings.json` |

推荐流程：

1. 调用 `/v1/modules` 找到目标 `module_id`。
2. 调用 `/v1/module/schema`，读取 `state_revision`、参数 `setting_id`、类型、范围和可选项。
3. 调用 `/v1/patch/plan`，提交 `module_id`、`base_revision`、`scope` 与 `changes`；检查响应中的 `ready`、`invalid` 和 `unsupported`。`scope` 可选 `patch` 或 `all_supported`。
4. 使用返回的 `plan_id` 调用 `/v1/patch/commit`。计划 5 分钟内有效且只能提交一次；期间参数被修改会因版本过期被拒绝，写入中途失败会自动回滚。
5. 修改先作用于运行中的客户端，确认无误后调用 `/v1/save/settings` 持久化。

可写类型包括 `boolean`、`number`、`mode`、`range`、`color`、`multi_option`、`named_option` 和带固定选项的 `string`。`SettingGroup`、`action` 及其他复杂类型仍会出现在 Schema 中，但只读或可能标记为不支持。

### MCP 客户端

MCP 客户端不能直接连接上述 HTTP 接口，需要配置一个 stdio MCP 适配器：从 `augustus/mcp/bridge.json` 读取 `url` 和 `token`，再转发以下 6 个工具：

- `oa_list_modules`
- `oa_get_module_schema`
- `oa_plan_module_patch`
- `oa_commit_module_patch`
- `oa_set_module_enabled`
- `oa_save_settings`

Bridge 只接受本机连接并使用每次启动随机生成的令牌，不要把运行中的 `bridge.json` 上传或分享给他人。

## 客户端离线包使用

1. 在 [Releases](https://github.com/hao016-debug/openaugustus-b4.23.3/releases) 下载最新的 `OpenAugustus-Geist-offline-*.zip`。
2. 完全退出启动器和游戏，并备份现有的 `.minecraft/versions/OpenAugustus-Geist`。
3. 解压离线包，将 `versions/OpenAugustus-Geist` 合并到 `.minecraft/versions`，将 `libraries` 合并到 `.minecraft/libraries`。压缩包内也附有 `MANUAL-INSTALL.md`。
4. 刷新启动器版本列表，选择 `OpenAugustus-Geist` 并使用 **Java 8** 启动。
5. 若启用版本隔离，游戏目录是 `.minecraft/versions/OpenAugustus-Geist`；否则是 `.minecraft`。下文 `<游戏目录>` 均按此对应。

注意事项：

- 离线包不包含 Minecraft 全局 `assets`、AI 模型、训练器、采样数据或用户配置；缺少声音、语言或贴图资源时，请用启动器补全原版 1.8/1.8.9 的 `assets`，或从已有安装复制 `assets`。
- 升级时不要删除已有的 `config`、`augustus` 和 `saves`，除非确认不需要原设置与存档。

### 武器模型资源（可选）

1. 从 `v4.24.1-geist` Release 下载 `blockdelta-config-assets.zip`，不要解压；后续版本不再重复上传该资源包。
2. 放到 `<游戏目录>/config/model/blockdelta-config-assets.zip`。
3. 启动后进入 `Render > WeaponModel` 启用，手持剑或斧即可查看模型。
4. 若资源位于其他位置，可将压缩包绝对路径，或包含 `weapon/w01` 的解压目录，写入 `<游戏目录>/config/model/blockdelta_path.txt`。

缺少武器模型资源不会导致客户端崩溃，但模型不会显示。
