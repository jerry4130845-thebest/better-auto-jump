# Better Auto Jump

初查根目录为空，无构建脚本、包装器、元数据、源码或 libs。按指定现代版本 Minecraft 1.21.1 / NeoForge 21.1 系列 / Java 21，采用脚手架 ModDevGradle、官方映射和 neoforge.mods.toml，纯客户端，不要求服务端安装。

|责任|文件及顺序|
|---|---|
|A|仅 PLAN.md，保留不覆盖。|
|B|先在空子目录 mc_scaffold，名 betterautojump，骨架移回根。负责所有 Gradle 文件、包装器、忽略文件、元数据及其模板、入口骨架。业务代码之前创建 .github/workflows/build.yml。保留生成的构建配置、依赖和测试。|
|C|接管 src/main/java 下客户端入口及预测逻辑、src/main/resources/assets/betterautojump/lang/{en_us,zh_cn}.json 和 README.md。|
|D|全部只读静态审查，反馈问题，不生成文件。|

## 验收与 API（2026-12-29 核验）
- 每次启动默认关闭。按 [NeoForge 键位文档](https://docs.neoforged.net/docs/1.21.1/misc/keymappings) 在物理客户端模组总线 RegisterKeyMappingsEvent 注册可改绑的 G；游戏总线 ClientTickEvent.Post 消费 consumeClick，游戏内每次切换在快捷栏上方显示本地化状态，键名与提示双语。不改原版自动跳跃设置。
- [MovementInputUpdateEvent 源码](https://raw.githubusercontent.com/neoforged/NeoForge/1.21.1/src/main/java/net/neoforged/neoforge/client/event/MovementInputUpdateEvent.java)：客户端游戏总线、输入更新后，不可取消。只对启用、在地、疾跑的本机玩家，在临界 tick 将 getInput() 的 [jumping 公共字段](https://mappings.dev/1.21.1/net/minecraft/client/player/Input.html) 置真。保留手动跳跃，排除潜行、骑乘、飞行、游泳、攀爬等非普通跑动。不写速度、位置或持续按键。
- 将当前水平速度与按朝向旋转的本 tick 输入加速度合成，考虑地面摩擦、斜向归一化及墙面阻挡。比较当前与预计移动后整个脚底薄层的方块碰撞形状：优先在有支撑即将变为完全无支撑的最后接触 tick 触发，中心越界但预计仍搭边不跳。必须覆盖不完整边缘：半砖、楼梯、地毯、窄边及斜出方块角，不得只查中心格。考虑原版先处理 Y 轴碰撞再水平移动，若已移出边缘、当前和预测脚底均无支撑但 onGround 仍为真，在相同疾跑条件下允许该 tick 兜底跳；onGround 为假绝不补跳。平地、贴墙、相邻同高台阶不误跳；斜跑和无落点悬崖同样可触发，不探测落点。UNVERIFIED：移动计算与碰撞辅助方法的具体签名、特殊摩擦及疾跑状态更新时序、动作栏方法签名，C 对照目标版本，D 标明未实测项。

## 四格跳复测修订（取代首版触发时机）

用户实测首版三格可过、四格落短，未见误跳。本轮只改 EdgePrediction 的触发时机及说明：当前脚底仍有支撑时放行最后一步；当前与预测都无支撑且原版仍判在地才请求跳跃。保留全部输入保护和实际碰撞形状检测。需复测同高度四格、半砖、斜角、贴边跑和松开 W；重点确认能捕获最后的在地 tick。

## 构建与风险

实现记录：入口先确认在地、疾跑、有前进输入且未使用物品。预测只查移动后脚底，当前在地由原版 onGround 判定，保留刚离开支撑的最后一刻。碰撞裁剪和支撑同时考虑方块与可碰撞实体。D 已核对主要 API；松开前进、物品减速和实体支撑问题已按审查意见处理。编译桩放在 .github/checks，由云端对产物编译并检查双语资源和元数据，避免把无测试框架的占位类当成 Gradle 测试。尚未云端构建或游戏内验证。
B：workflow_dispatch 或 push 的 head_commit.message 为 build 时执行，Ubuntu + JDK 21，赋予包装器执行权限，仅云端运行 ./gradlew build，建议 30 分钟。筛出唯一主 JAR，排除源码、文档等，数量不符报错；[upload-artifact v7](https://github.com/actions/upload-artifact/blob/v7/action.yml) 指定单文件及 archive: false，原名直传，不能用压缩等级 0 替代。

D：本地 mc_gradle 任务列表为空。核对工作流、包装器齐全、版本与 ID 一致、客户端隔离、事件总线、语言键、触发边界及无副作用。所有阶段禁止本地构建、下载实例、启动游戏、Git 写入、装包或修改既有测试、配置和依赖。无需外置 JAR。用户提交后才可云端验证依赖解析与编译；静态审查不能证明实际跳跃时机。

## 四格偶发落短：方案 A
用户实测起跳正常，允许微调前进输入，不改物理、G 开关或实际起跳逻辑。仅普通稳速直线疾跑跨同高四格空隙时逐刻重算：原轨迹第 9 步首次失去支撑且预计落短，才试算仅本刻将 forwardImpulse 调至 0.82。计入损速后须保持疾跑、第 9 步仍有支撑、第 10 步无支撑且落点有余量才采用。下刻原轨迹可过就不干预；落点检查仅约束微调。
A 仅追加本节，B 只读核对骨架和 Actions，C 仅改 EdgePrediction.java 与 README.md，D 只读审查。全程不构建、不改测试或配置、不写 Git。

## 单格后沿重新起跑
用户每跳都退至单块后沿再疾跑。旧第九步方案要求起跳块背后连续两格实心，孤立平台必定跳过校准。范围仅 EdgePrediction、README 和本记录。为孤立普通平台单独按实测水平惯性试算全速及收步一、两刻，逐刻重新决策。保留长跑道、G、边缘判定、手动输入保护。复测同高单块四格、三格、偏角和中止前进。

## 方案 C：双模式（取代前述单模式限制）
G 总开关默认关，H 在原版极限（默认）与激进辅助间切换，均可改键，彩色中英动作栏反馈。原版极限逐刻模拟多种输入组合的 X/Z 轨迹，重点覆盖单格后沿重新疾跑，只调输入、不写速度。激进辅助不收步，只在同高普通完整起落块之间恰有四格空隙且预计落短时，一次性按缺口限量补偿水平速度，保留 Y；手动跳、其他距离、无落点均不补偿，不限制原有自动跳跃。

2026-12-31 核验 NeoForge 1.21.1：[输入钩子](https://github.com/neoforged/NeoForge/blob/1.21.1/patches/net/minecraft/client/player/LocalPlayer.java.patch) 紧随 input.tick，早于物品减速；[跳跃钩子](https://github.com/neoforged/NeoForge/blob/1.21.1/patches/net/minecraft/world/entity/LivingEntity.java.patch) 位于 jumpFromGround 设置 hasImpulse 后，按事件时实际速度预测，勿重复计入疾跑冲量。[LivingEvent.LivingJumpEvent](https://github.com/neoforged/NeoForge/blob/1.21.1/src/main/java/net/neoforged/neoforge/event/entity/living/LivingEvent.java) 在游戏总线且不可取消，不区分手动来源。仅本模组主动将跳跃输入从假置真时记录本机玩家、世界与当前 tick；在同刻匹配事件中复核模式及输入并一次消费。请求撤销、切换、换人换世界或刻末未起跳立即清除，不跨刻补偿。

A 仅追加本节；B 只读核对 Actions；C 仅改 Java、lang 和 README；D 只读反例审查。仅用户触发云端构建，不在本地构建、不写 Git、不动测试、配置或依赖。
