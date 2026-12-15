# AVL 树可视化

一个在浏览器里逐帧“看”AVL 树旋转的交互式页面：左边输入数值点按钮，中间看树自己动，右边是伪代码、状态和操作日志。

**纯单文件 HTML，零依赖，双击即开。**（[在线体验](https://xiaozaza45.github.io/avl-visualizer/) — 部署后生效）

## 功能

| 操作 | 说明 |
|---|---|
| 插入 / 删除 | 输入数值后点按钮，逐帧演示递归、回溯 `up`、旋转 |
| 随机生成 | 按「初始数据」里的数量（3–40）生成一组不重复的随机数，逐帧建树 |
| 清空 | 清空整棵树 |
| 建树并判别 | 输入先序序列（如 `5,2,1,3,7,8`），建 BST 后判断是不是 AVL，不平衡的节点标红 |
| 转成平衡 | 中序取节点、二分重建，把当前树变成完全平衡的 AVL |
| 对比演示 | 依次插入 1..10：左侧统计比较/旋转次数，右侧卡片给出「AVL 高度 vs 普通 BST 高度」 |
| 显示 h / bf / sz | 节点徽章开关，`bf` 超过 ±1 会变红 |
| 回放 .jsonl | 拖入或选择 JSONL，逐帧回放（对接 Java 输出的 trace） |

播放器：⏮ ◀ ▶ ▶▶ ⏭、进度条、0.5×～4× 调速；快捷键 空格 / ← → / Home End / + −。

画布下方还有一块**辅助结构面板**，跟着帧一起变：建树判别时显示单调栈（含弹出动画），插入/删除时显示递归路径，转平衡时显示中序数组。

## 怎么做的

- 页面里的算法是 [`java/Main.java`](java/Main.java) 的**逐行移植**（同一套 `up / leftRotate / rightRotate / maintain / add / remove`，同样 1-based、`0` 表示空），不是另一套实现。
- 每一帧记录：整棵树快照 + 当前伪代码行号 + 高亮节点 + 辅助结构，前端按帧回放。
- 可选：Java 通过 SSE 实时推帧，页面用 `EventSource` 接。

## 快速开始

```bash
git clone https://github.com/xiaozaza45/avl-visualizer.git
cd avl-visualizer
```

双击 `index.html`。打开时会随机生成 10 个数建好一棵树；想换一批，在「初始数据」里改数量再点「随机生成」。

## 测试

```bash
python tests/extract_test.py   # 从 index.html 抽出算法层，生成 tests/core_test.js
node tests/core_test.js        # 跑对拍
```

覆盖：200 轮 × 200 次随机增删对拍并校验 AVL 不变量、重复 key 计数、动画版与静默版结果一致、辅助栈帧非空等。

## Java 实时联动（可选）

```bash
cd java
javac -encoding UTF-8 Main.java
java Main --serve          # 起 SSE 服务 127.0.0.1:8080，等浏览器连上
```

然后在页面里点「连接 Java（实时）」，Java 检测到连接后开始执行，页面逐帧跟随。不连时照旧只写 `trace.jsonl`，两边互不影响。端口被占用时改 `Main.java` 里 `startServer(8080)` 的号码。

Java 每一步通过 `emit()` 推一行 JSON 到 `/events`，页面用 `EventSource` 接收。一帧长这样：

```json
{"step":12,"kind":"tree","msg":"右子树过高 → 左旋 65","code":7,"hi":[65,91],
 "nodes":[[41,41,20,65,2,1,3],[20,20,0,0,1,1,1],[65,65,0,91,1,1,2],[91,91,0,0,1,1,1]]}
```

`nodes` 每项 `[id, key, left, right, h, cnt, sz]`；`hi` 高亮节点；`code` 伪代码行号 0–7。

## 目录

```
avl-visualizer/
├─ index.html          单文件页面，无依赖（GitHub Pages 入口）
├─ demo/avl_demo.jsonl 示例 trace
├─ java/Main.java      Java 算法 + SSE 服务
└─ tests/              抽出算法层跑对拍的脚本
```

## License

[MIT](LICENSE)
