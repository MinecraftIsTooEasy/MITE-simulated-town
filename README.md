# 模拟城市 Simulated Town（MITE 1.6.4 移植版）

把 1.12.2 Forge 版 [Simulated Town](https://trhsy.github.io/) 还原到 **Minecraft 1.6.4 + MITE + FishModLoader** 的实现。

- 原版作者：Trhsy　|　移植维护：mcnb_Flash
- 本仓库：[https://github.com/mcnb-Flash/MITE-simulated-town/](https://github.com/mcnb-Flash/MITE-simulated-town/)
- 当前版本：`1.0.7`
- 完整变更记录：[模拟城市移植更新日志.md](模拟城市移植更新日志.md)

## 这是什么

向世界生成市民（Sim-U-Folks），雇佣他们建造、挖矿、种田、烘焙、送货、改造地形，并管理住宅、商店、银行与城市收支。

- **350 个建筑蓝图**：住宅 / 商业 / 工业 / 装饰 / 特殊，按分类检索，支持名称搜索。
- **市民闭环**：生成、成长（周三/周六）、种族与特质、饥饿与进食、寿命与寿终、婚恋生育、住宅分配、岗位派遣。
- **职业与业态**：建造、农耕、采矿、商店/工厂、畜牧、地形规划、路径箱快递员；另有银行 ATM、花店与杂货商摊位、风车加工。
- **经济**：房租、工作箱工资、商店售货、逐块建造扣费（钱不够停工、补钱续建）、创造模式免材料。
- **城市数据界面**：原版顶部样式与移植版左下角样式可切换，随金钱/人口/天数变化实时同步。
- **音效与语音**：搬运原版 145 个音效，右键市民的问候语音受配置开关控制。

## 环境与前置

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| Minecraft | `1.6.4-MITE` | MITE 客户端 |
| FishModLoader | `3.4.2`（最低 `3.4.0`） | 必需 |
| RustedIronCore | `1.5.5` | 必需前置 |
| ManyLib | `2.3.0` | 可选，仅用于配置菜单；缺少不影响游玩 |
| Java / Gradle | JDK`17` / Gradle `8.5` | 仅构建时需要 |

## 安装

1. 安装 FishModLoader 3.4.2 与 RustedIronCore 1.5.5。
2. 将 `[模拟城市]simulated-town-1.0.7.jar` 放入 `mods/`（**只保留一个 sim jar**，多个会触发重复 mod id）。
3. 进入世界，用 **模拟城市启动卷轴** 右键开启玩法并选择模式（正常 / 创造 / 专业），或执行 `/sim start`。

## 常用命令

| 命令 | 作用 |
| --- | --- |
| `/sim status` | 查看运行状态、资金、天数、星期、待雇人数 |
| `/sim start` / `/sim stop` | 开启 / 关闭城市玩法 |
| `/sim money <金额>` / `/sim setmoney <金额>` | 增减 / 直接设置资金（可为负） |
| `/sim spawn [数量]` | 生成市民（默认 1，上限 30） |
| `/sim buildings` / `/sim homes` / `/sim jobs` / `/sim shops` | 查看建筑、入住、施工任务、商店业态 |
| `/sim config` | 中文列出配置项及当前值 |
| `/sim save` | 立即保存城市数据并写一份备份 |
| `/sim clean [半径]` | 清理残留的不可见方块（默认 16，最大 32） |
| `/sim build` | dev 专属：弹出建筑界面自选，免耗建造（需 mods 内有 **[创造破解]DevHackMod**） |

别名：`/credits <金额>` = `setmoney`，`/generateNPC [数量]` = `spawn`，`/simmode` = 弹启动模式界面。

## 配置

| 文件 | 键 | 作用 |
| --- | --- | --- |
| `config/sim.json` | `npcNameStyle`、`autoSaveInterval`、`populationLimit`、`folkTalking`、`stopRain` 等 | 需 ManyLib 才能图形化编辑；`npcNameStyle` 支持 `auto`（默认，跟随游戏语言）/ `zh` / `en`；`autoSaveInterval` 默认 300 秒 |
| `config/sim-hud.properties` | `useOriginalHud` | `true`（默认）= 原版顶部单行 UI；`false` = 移植版左下角三行 UI，避开聊天框。改完无需重进游戏 |
| `config/sim-merchant.properties` | `allowVanillaStacking` | `true`（默认）= 装载「作弊-原版堆叠」模组时建筑商按 64 个一组交易；`false` = 按 MITE 实际堆叠上限收/卖，按包计价 |

自动备份只保留最近 5 份。

## 从源码构建

```bash
JAVA_HOME="X:/your java home/jdk17" ./gradlew clean build -x test --offline
```

产物在 `build/libs/[模拟城市]simulated-town-1.0.7.jar`。

### 本地依赖 jar（必需，未随仓库提交）

`build.gradle` 引用 `.local-jars/` 下的三个 jar，clone 后需自行放置：

| 文件 | 来源 | 校验 |
| --- | --- | --- |
| `FishModLoader-3.4.2.jar` | FishModLoader 官方 GitHub Release | SHA-256`991b5dff63d357b7931c4e68487af78883e6c6ccb2b68dbaba7e8afff5b86fcb` |
| `RustedIronCore-1.5.5.jar` | ModdedMITE Maven | 约 567 KB，解开 zip 检查完整性 |
| `ManyLib-2.3.0.jar` | MaLiLib 的 MITE 移植 Release | SHA-256`be8e303ddda4cbbffa8778446ff209ac1cc5a56b65d55e3015b18e9256bdc61e` |

> 注意：`ManyLib` 必须是完整包（约 314 KB），早前遇到的 64 KB 截断残片会导致构建/加载失败。

## 范围说明

本仓库只含 FML 3.4.2 主树（`src/`）。FML 1.4.2 分支（`fml142/`）不在本仓库的范围内。

## 版权声明

原版 Simulated Town 由 Trhsy 创作并保留全部权利。本仓库为学习研究用途的非官方移植实现，不提供任何开源许可，源码不对外公开。
