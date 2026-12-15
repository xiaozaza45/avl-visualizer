# -*- coding: utf-8 -*-
"""从 HTML 里抽出算法层，跑对拍（不依赖 DOM）。"""
import re, sys, io, os
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

BASE = os.path.dirname(os.path.abspath(__file__))
html = open(os.path.join(BASE, "..", "index.html"), encoding="utf-8").read()
start = html.index("var MAXN = 4096;")
end = html.index("/* ============================================================\n   *  渲染层")
core = html[start:end]

harness = r"""
function inorderKeys(u, out) {
  if (!u) return;
  inorderKeys(Lft[u], out);
  out.push(key[u] + ":" + cArr[u]);
  inorderKeys(Rgt[u], out);
}
function check(u) {
  if (!u) return 0;
  var a = check(Lft[u]), b = check(Rgt[u]);
  if (a < 0 || b < 0) return -1;
  if (Math.abs(a - b) > 1) return -1;
  if (Hgt[u] !== Math.max(a, b) + 1) return -1;
  if (szArr[u] !== szArr[Lft[u]] + szArr[Rgt[u]] + cArr[u]) return -1;
  return Math.max(a, b) + 1;
}
function snapshot() { var o = []; inorderKeys(head, o); return o; }

var rnd = (function () { var s = 20261209; return function () { s = (s * 1103515245 + 12345) & 0x7fffffff; return s / 0x7fffffff; }; })();
var bad = 0;
for (var round = 0; round < 200 && bad === 0; round++) {
  clearTree(); FRAMES = []; REC = false;
  var ref = new Map();
  for (var op = 0; op < 200; op++) {
    var v = Math.floor(rnd() * 60);
    if (rnd() < 0.6 || ref.size === 0) {
      head = add(head, v);
      ref.set(v, (ref.get(v) || 0) + 1);
    } else {
      var ks = Array.from(ref.keys());
      var pick = ks[Math.floor(rnd() * ks.length)];
      head = remove(head, pick);
      var c = ref.get(pick) - 1;
      if (c === 0) ref.delete(pick); else ref.set(pick, c);
    }
    var got = snapshot();
    var want = [];
    Array.from(ref.keys()).sort(function (a, b) { return a - b; }).forEach(function (k) {
      want.push(k + ":" + ref.get(k));
    });
    if (got.join("|") !== want.join("|")) { bad++; console.log("内容不符 round", round, "op", op); break; }
    if (check(head) < 0) { bad++; console.log("AVL 不变量破坏 round", round, "op", op); break; }
  }
}
console.log("case1 增删对拍 + AVL 不变量:", bad === 0 ? "OK" : "FAIL");

// 先序建树 + 判别
clearTree(); buildFromPreorder([5,2,1,3,7,8]);
console.log("case2 isAvl(5,2,1,3,7,8) =", isAvl().ok, "(期望 true)");
clearTree(); buildFromPreorder([1,2,3]);
console.log("case2 isAvl(1,2,3)       =", isAvl().ok, "(期望 false)");
clearTree(); buildFromPreorder([]);
console.log("case2 isAvl(空)          =", isAvl().ok, "(期望 true)");

// 一般 BST -> 平衡
clearTree(); buildFromPreorder([1,2,3,4,5,6,7]);
var before = isAvl().ok, snapBefore = snapshot();
toBalanced();
var after = isAvl().ok, snapAfter = snapshot();
console.log("case3 斜链 1..7: 转换前", before, "转换后", after, "| 中序不变:", snapBefore.join() === snapAfter.join());

// 重复 key
clearTree(); head = add(head, 7); head = add(head, 7);
console.log("case4 重复 key: cnt =", cArr[head], ", sz =", szArr[head], "(期望 2, 2)");

// 旋转时不能出现"缺点"的帧：只插入时，帧里的节点数必须单调不减
clearTree(); FRAMES = []; REC = true; pendingRot = null;
for (var q = 1; q <= 10; q++) head = add(head, q);
var counts = FRAMES.map(function (f) { return f.nodes.length; });
var drops = 0;
for (var z = 1; z < counts.length; z++) if (counts[z] < counts[z - 1]) drops++;
console.log("case5 插入 1..10：帧数", counts.length, "| 末帧节点", counts[counts.length - 1],
            "| 节点数回退次数", drops, drops === 0 ? "OK" : "FAIL");
var rotFrames = FRAMES.filter(function (f) { return f.code === 7; }).length;
console.log("case5 旋转帧数 =", rotFrames, "(应 > 0，旋转仍要能看见)");

// 带帧的建树/判别，必须和静默版结果一致
REC = false;
var same = true, verdictSame = true;
for (var t = 0; t < 400; t++) {
  var n = 1 + Math.floor(rnd() * 8), used2 = {}, seq = [];
  while (seq.length < n) { var vv = Math.floor(rnd() * 30); if (!used2[vv]) { used2[vv] = 1; seq.push(vv); } }
  clearTree(); buildFromPreorder(seq);
  var a = []; inorderKeys(head, a);
  var ok1 = isAvl().ok, bad1 = isAvl().bad.length;

  clearTree(); buildAnimated(seq);
  var b = []; inorderKeys(head, b);
  var bad2 = checkAnimated().length;

  if (a.join("|") !== b.join("|")) { same = false; console.log("case6 结构不一致", seq); break; }
  if (ok1 !== (bad2 === 0) || bad1 !== bad2) { verdictSame = false; console.log("case6 判别不一致", seq, ok1, bad2); break; }
}
console.log("case6 动画建树与静默版结构一致:", same ? "OK" : "FAIL");
console.log("case6 动画判别与 isAvl 一致:  ", verdictSame ? "OK" : "FAIL");

// 帧里要带上辅助栈信息
REC = true;
clearTree(); FRAMES = []; auxKind = "stack";
buildAnimated([5, 2, 1, 3, 7, 8]);
var withStack = FRAMES.filter(function (f) { return f.aux && f.aux.items && f.aux.items.length; }).length;
var withPop = FRAMES.filter(function (f) { return f.aux && f.aux.pop && f.aux.pop.length; }).length;
console.log("case7 建树帧带单调栈:", withStack, "/", FRAMES.length, "| 其中弹出帧", withPop,
            (withStack > 0 && withPop > 0) ? "OK" : "FAIL");

clearTree(); FRAMES = []; auxKind = "path"; path = [];
head = add(head, 5); head = add(head, 2); head = add(head, 7);
var withPath = FRAMES.filter(function (f) { return f.aux && f.aux.title.indexOf("路径") >= 0; }).length;
console.log("case7 插入帧带递归栈:", withPath, "/", FRAMES.length, withPath > 0 ? "OK" : "FAIL");
"""

js = "(function(){\n" + core + "\n" + harness + "\n})();\n"
p = os.path.join(BASE, "core_test.js")
os.makedirs(os.path.dirname(p), exist_ok=True)
open(p, "w", encoding="utf-8").write(js)
print("wrote", p, len(js), "bytes")
