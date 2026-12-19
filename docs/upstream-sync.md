# 上游同步工作流

Zime 是 [Trime](https://github.com/osfans/trime) 的分支，包名已迁移为
`io.github.zhis.zime`、应用名为 `Zime`。本文件说明如何把上游更新合并进来并重新套用改名。

## 当前状态

- 上游远程：`upstream` = `https://github.com/osfans/trime.git`
- 分叉点：`69cec57`（即上游 `develop` 当前头）。`git merge-base HEAD upstream/develop`
  能解析出该提交，说明 Zime 与上游**共享祖先，可直接合并**。
- 上游分支：`develop`（默认分支、分叉基线）、`main`。
- 本地为浅克隆（shallow），但合并基线 `69cec57` 已在本地，合并可行。
  如需完整历史：`git fetch --unshallow upstream`（需网络稳定，GitHub 近期有 502/504）。

## 同步步骤

1. 拉取上游
   ```sh
   git fetch upstream
   ```
2. 合并（跟踪上游活跃分支；分叉基线是 `develop`）
   ```sh
   git merge upstream/develop
   ```
3. 处理冲突
   - 已启用 `git rerere`（`rerere.enabled=true`），会自动复用既往冲突的解法。
   - 改名导致的冲突原则：**保留 Zime 的包名/路径，套用上游的内容改动**。
4. 重新套用改名
   ```sh
   bash script/rebrand.sh
   ```
   - 移动残留的 `com/osfans/trime` 目录到 `io/github/zhis/zime`
   - 移动 Room schema 目录
   - 把源码/配置/主题中的 `com.osfans.trime` 替换为 `io.github.zhis.zime`
     （转义点号，不会误伤 `github.com/osfans/trime` 这类 URL）
5. 手工核对脚本未覆盖的部分
   - JNI 原生符号 `Java_com_osfans_trime_*` → `Java_io_github_zhis_zime_*`
   - `app/src/main/jni/librime_jni/jni-utils.h` 中的斜杠描述符
   - git 在「旧路径 + 新路径」同时留下的冲突文件
6. 校验构建
   ```sh
   ./gradlew :app:compileDebugKotlin   # 或 ./Build.fish 完整出包
   ```
7. 提交并推送
   - 按 Conventional Commits 写标题与正文，**先交用户审阅**，再推送。

## 注意

- 包名变更即 IME 组件名变更：升级需**卸载重装并重新启用输入法**；
  Rime 用户目录、SharedPreferences、Room 数据库、同步清单**不会自动迁移**。
- `script/rebrand.sh` 只处理机械部分，仍由维护者核对合并结果与构建。
- 上游若把活跃开发迁到 `main`，改跟踪 `upstream/main` 即可（步骤同上）。