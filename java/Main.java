import java.io.*;
import java.util.*;
import java.math.*;
import java.net.InetSocketAddress;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import com.sun.net.httpserver.HttpServer;

public class Main {

	public static final int MAXN = 100005;   // ★ 原来没有 final

	public static int head = 0, cnt = 0;
	public static int[] count = new int[MAXN], sz = new int[MAXN], left = new int[MAXN], right = new int[MAXN], key = new int[MAXN], height = new int[MAXN];

	//==================== 可视化埋点（不影响算法本身）====================
	//每一步输出一行 JSON，页面读它逐帧回放；tout == null 时什么都不做
	public static PrintWriter tout = null;
	public static int stepNo = 0;

	public static void traceOpen(String path) throws IOException {
		tout = new PrintWriter(new OutputStreamWriter(new FileOutputStream(path), "UTF-8"));
		stepNo = 0;
	}

	public static void traceClose() {
		if (tout != null) {
			tout.flush();
			tout.close();
			tout = null;
		}
	}

	//从 head 深度优先收集节点，写成 [id,key,left,right,h,count,sz]
	public static void collect(int u, StringBuilder sb, boolean[] first) {
		if (u == 0) return;
		if (!first[0]) sb.append(',');
		first[0] = false;
		sb.append('[').append(u).append(',').append(key[u]).append(',')
			.append(left[u]).append(',').append(right[u]).append(',')
			.append(height[u]).append(',').append(count[u]).append(',').append(sz[u]).append(']');
		collect(left[u], sb, first);
		collect(right[u], sb, first);
	}

	//一下是实时推送用到的：所有已连接的浏览器
	public static final List<OutputStream> clients = new CopyOnWriteArrayList<>();
	public static boolean LIVE = false;

	//启动 SSE 服务：浏览器连 http://127.0.0.1:8080/events
	public static void startServer(int port) throws IOException {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
		server.createContext("/events", ex -> {
			ex.getResponseHeaders().add("Content-Type", "text/event-stream; charset=utf-8");
			ex.getResponseHeaders().add("Cache-Control", "no-cache");
			ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");   // 页面是本地文件，需要它
			ex.sendResponseHeaders(200, 0);
			OutputStream os = ex.getResponseBody();
			clients.add(os);
			try {
				os.write(": connected\n\n".getBytes("UTF-8"));
				os.flush();
				while (true) {
					Thread.sleep(5000);
					os.write(": ping\n\n".getBytes("UTF-8"));
					os.flush();
				}
			} catch (Exception e) {
				// 浏览器关掉连接就会走到这里
			} finally {
				clients.remove(os);
			}
		});
		server.setExecutor(Executors.newCachedThreadPool());
		server.start();
	}

	//code：伪代码行号 0~7；hi：要高亮的节点编号
	public static void emit(String msg, int code, int... hi) {
		if (tout == null && clients.isEmpty()) return;
		StringBuilder sb = new StringBuilder(256);
		sb.append("{\"step\":").append(stepNo++);
		sb.append(",\"kind\":\"tree\",\"msg\":\"").append(msg).append('"');
		sb.append(",\"code\":").append(code);
		sb.append(",\"hi\":[");
		for (int i = 0; i < hi.length; i++) {
			if (i > 0) sb.append(',');
			sb.append(hi[i]);
		}
		sb.append("],\"nodes\":[");
		collect(head, sb, new boolean[]{true});
		sb.append("]}");

		String line = sb.toString();
		if (tout != null) tout.println(line);
		if (!clients.isEmpty()) {
			byte[] bytes = ("data: " + line + "\n\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
			for (OutputStream os : clients) {
				try {
					os.write(bytes);
					os.flush();
				} catch (IOException e) {
					clients.remove(os);
				}
			}
			if (LIVE) {
				try { Thread.sleep(90); } catch (InterruptedException e) { }
			}
		}
	}
	//==================================================================

	//修正信息
	public static void up(int i) {
		sz[i] = sz[left[i]] + sz[right[i]] + count[i];
		height[i] = Math.max(height[left[i]], height[right[i]]) + 1;
	}

	//旋转操作本质是等价二叉搜索树的等价转换
	//
	//左旋
	//    小              中
	//     \            /   \
	//      中   -->   小    大
	//    /  \               \
	// other  大             other
	//将当前节点记作i,右儿子记作r,右儿子的左儿子记作rl
	//左旋操作要做的就是把i放到r的左儿子上，原来r的左儿子成为i的右儿子，把r挂到原来i的父结点上
	public static int leftRotate(int i) {
		int r = right[i];
		right[i] = left[r];
		left[r] = i;
		up(i);
		up(r);
		return r;
	}

	//右旋
	//      /                    /
	//     大                   中
	//    /  \                 / \
	//   中   other1   -->    小  大
	//  / \                      /  \
	// 小  other2             other2 other1
	//造成的影响：固定当前节点的位置为i的位置
	//假如说是LL型子树
	//那么h[中] > h[other1]   h[小] > h[other2]
	//调整过后h[小]不变即左子树高度-1， h[大]即右子树高度等于max(h[other1], h[other2]) + 1

	public static int rightRotate(int i) {
		int l = left[i];
		left[i] = right[l];
		right[l] = i;
		up(i);
		up(l);
		return l;
	}

	//来到当前节点，判断当以当前节点为根的子树是否平衡
	//不平衡的话就进行相应的调整
	//
	public static int maintain(int i) {
		int hl = height[left[i]];
		int hr = height[right[i]];
		//左树高度偏大
		if (hl - hr > 1) {
			int old = key[i];                                        // ★ 旋转前记下原根
			//LL
			if (height[left[left[i]]] >= height[right[left[i]]]) {
				i = rightRotate(i);
				emit("左子树过高 → 右旋 " + old + "，" + key[i] + " 上位", 7, i, old);   // ★ 埋点
			}
			//LR
			//先对左树左旋然后再对i右旋
			else {
				left[i] = leftRotate(left[i]);
				i = rightRotate(i);
				emit("LR 型 → 双旋，" + key[i] + " 上位", 7, i, old);                     // ★ 埋点
			}
		}
		//右树高度偏大
		else if (hr - hl > 1) {
			int old = key[i];                                        // ★ 旋转前记下原根
			//RR
			if (height[right[right[i]]] >= height[left[right[i]]]) {
				i = leftRotate(i);
				emit("右子树过高 → 左旋 " + old + "，" + key[i] + " 上位", 7, i, old);   // ★ 埋点
			}
			//RL
			else {
				right[i] = rightRotate(right[i]);
				i = leftRotate(i);
				emit("RL 型 → 双旋，" + key[i] + " 上位", 7, i, old);                     // ★ 埋点
			}
		}
		return i;
	}

	public static void add(int num) {
		head = add(head, num);
	}

	public static int add(int i, int num) {
		if (i == 0) {
			key[++cnt] = num;
			height[cnt] = sz[cnt] = count[cnt] = 1;
			emit("新建节点 " + num, 1, cnt);                                   // ★ 埋点
			return cnt;
		}
		if (key[i] == num) {
			count[i]++;
			up(i);
			emit(num + " 已存在，词频 +1（×" + count[i] + "）", 2, i);        // ★ 埋点
			return i;
		} else if (key[i] > num) {
			emit(num + " < " + key[i] + "，往左走", 3, i);                     // ★ 埋点
			left[i] = add(left[i], num);
		} else {
			emit(num + " > " + key[i] + "，往右走", 4, i);                     // ★ 埋点
			right[i] = add(right[i], num);
		}
		up(i);
		emit("回溯到 " + key[i] + "：h=" + height[i] + ", sz=" + sz[i], 5, i); // ★ 埋点
		return maintain(i);
	}

	public static void remove(int num) {
		head = remove(head, num);
	}

	public static int remove(int i, int num) {
		if (i == 0) {
			return 0;
		}
		if (key[i] > num) {
			left[i] = remove(left[i], num);
		} else if (key[i] < num) {
			right[i] = remove(right[i], num);
		} else {
			if (count[i] > 1) {
				count[i]--;
				emit(num + " 有多个，词频 -1（×" + count[i] + "）", 2, i);          // ★ 埋点
			}
			//1.当前节点是根节点
			//直接返回0，相当于当前节点的父节点直接把当前节点删掉
			//2,3.仅有左子树或仅有右子树
			//相当于把非空子树挪到当前位置
			//4.当前节点左右子树均不为空
			//找右树上最左节点（此节点的key满足大于左子树且小于右子树）
			//用这个节点替换当前节点
			else {
				int l = left[i], r = right[i];
				if (l == 0 && r == 0) {
					emit("删除叶子 " + num, 7, i);                                  // ★ 埋点
					return 0;
				} else if (l != 0 && r == 0) {
					emit(num + " 只有左孩子，左孩子顶替", 7, i, l);                  // ★ 埋点
					return l;
				} else if (l == 0 && r != 0) {
					emit(num + " 只有右孩子，右孩子顶替", 7, i, r);                  // ★ 埋点
					return r;
				} else {
					//找到最左节点
					int mostLeft = right[i];
					while (left[mostLeft] != 0) {
						mostLeft = left[mostLeft];
					}
					emit(num + " 有两个孩子，用后继 " + key[mostLeft] + " 顶替", 7, i, mostLeft);   // ★ 埋点
					//删除该节点并沿途进行调整
					right[i] = removeMostLeft(right[i], mostLeft);
					//用mostLeft替换i
					left[mostLeft] = left[i];
					right[mostLeft] = right[i];
					i = mostLeft;
				}
			}
		}
		up(i);
		emit("回溯到 " + key[i] + "：h=" + height[i] + ", sz=" + sz[i], 5, i);      // ★ 埋点
		return maintain(i);
	}

	public static boolean isAvlTree(int[] order) {
		//先建树
		//用单调栈来辅助建树
		//如果当前元素比栈顶元素小，则为栈顶元素的左儿子
		//否则的话就找到最后一个被弹出的元素last，此节点是last节点的右儿子
		int n = order.length, timer = 0;
		int[] k2 = new int[n + 1], l = new int[n + 1], r = new int[n + 1], h = new int[n + 1];
		Deque<Integer> dq = new ArrayDeque<>();

		for (int x : order) {
			int u = ++timer;
			k2[u] = x;
			int last = 0;
			while (!dq.isEmpty() && k2[dq.peekLast()] < x) last = dq.pollLast();
			if (last != 0) r[last] = u;
			else if (!dq.isEmpty()) l[dq.peekLast()] = u;
			dq.offerLast(u);
		}
		//用dfs检查
		return n == 0 || dfs(1, l, r, h);   // ★ 原来 n>0 短路，空树会被判成"不是 AVL"
	}

	public static boolean dfs(int i, int[] l, int[] r, int[] h) {
		h[i] = 1;
		boolean res = true;
		if (l[i] != 0) {
			res &= dfs(l[i], l, r, h);
			h[i] = Math.max(h[i], h[l[i]] + 1);
		}
		if (r[i] != 0) {
			res &= dfs(r[i], l, r, h);
			h[i] = Math.max(h[i], h[r[i]] + 1);
		}
		if (Math.abs(h[l[i]] - h[r[i]]) > 1) {
			return false;
		}
		return res;
	}

	public static int removeMostLeft(int i, int mostLeft) {
		if (i == mostLeft) {
			return right[i];
		} else {
			left[i] = removeMostLeft(left[i], mostLeft);
		}
		up(i);
		return maintain(i);
	}

	public static int[] ids = new int[MAXN];
	public static int k;

	//hd头节点，把以hd为根的树重排成完全平衡，返回新的根
	//★ 原来返回 void 且把 build 的返回值丢掉了，新根接不回去；也没调 fix，height/sz 还是旧值
	public static int toAvlTree(int hd, int[] l, int[] r) {
		k = 0;
		//发现能通过一般二叉搜索树的中序遍历实现一个对应val是有序数组的下标数组
		//这个有序数组的中位数就是根节点
		//按照这个思路递归就行
		inorder(hd, l, r);
		int newRoot = build(1, k, l, r);
		fix(newRoot, l, r);
		return newRoot;
	}

	//填ids
	public static void inorder(int u, int[] l, int[] r) {
		if (u == 0) return;
		inorder(l[u], l, r);
		ids[++k] = u;
		inorder(r[u], l, r);
	}

	public static int build(int lo, int hi, int[] l, int[] r) {
		if (hi < lo) return 0;
		int mid = (hi + lo) >> 1;
		int u = ids[mid];
		l[u] = build(lo, mid - 1, l, r);
		r[u] = build(mid + 1, hi, l, r);
		return u;
	}

	public static void fix(int u, int[] l, int[] r) {
		if (u == 0) return;      // ★ 原来缺这一行，走到空节点会无限递归
		fix(l[u], l, r);
		fix(r[u], l, r);
		up(u);
	}

	public static void clear() {
		Arrays.fill(key, 1, cnt + 1, 0);
		Arrays.fill(height, 1, cnt + 1, 0);
		Arrays.fill(left, 1, cnt + 1, 0);
		Arrays.fill(right, 1, cnt + 1, 0);
		Arrays.fill(count, 1, cnt + 1, 0);
		Arrays.fill(sz, 1, cnt + 1, 0);
		Arrays.fill(ids, 1, cnt + 1, 0);   // ★ 顺带把 ids 也清了
		cnt = 0;
		head = 0;
		k = 0;
	}

	//★ 原来 main 是空的：这里既做自检，也把整个过程录成 trace.jsonl 给可视化页面
	public static void main(String argv[]) throws Exception {
		boolean serve = false;
		String path = "trace.jsonl";
		for (String a : argv) {
			if (a.equals("--serve")) serve = true;
			else if (!a.startsWith("--")) path = a;
		}

		System.out.println("isAvlTree(5,2,1,3,7,8) = " + isAvlTree(new int[]{5, 2, 1, 3, 7, 8})); // 期望 true
		System.out.println("isAvlTree(1,2,3)       = " + isAvlTree(new int[]{1, 2, 3}));          // 期望 false
		System.out.println("isAvlTree()            = " + isAvlTree(new int[]{}));                 // 期望 true

		if (serve) {
			startServer(8080);
			LIVE = true;
			System.out.println("SSE 已启动: http://127.0.0.1:8080/events");
			System.out.println("打开页面点「连接 Java」，这里最多等 60 秒…");
			long t0 = System.currentTimeMillis();
			while (clients.isEmpty() && System.currentTimeMillis() - t0 < 60000) Thread.sleep(200);
			if (clients.isEmpty()) {
				System.out.println("没人连接，改成只写文件");
				LIVE = false;
			} else {
				System.out.println("浏览器已连接，开始执行");
			}
		}

		traceOpen(path);
		emit("空树。准备依次插入 41, 20, 65, 11, 29, 50, 91, 32, 72, 99", 0);

		int[] ops = {41, 20, 65, 11, 29, 50, 91, 32, 72, 99};
		for (int v : ops) {
			emit("插入 " + v, 0);
			add(v);
			emit("插入 " + v + " 完成，整棵树仍然平衡", 6);
		}
		System.out.println("插入 10 个后: N=" + sz[head] + ", h=" + height[head]);

		emit("再插入一次 99（重复 key 只加词频）", 0);
		add(99);
		System.out.println("再插一次 99: N=" + sz[head] + ", 99 的词频=" + count[find(99)]);

		emit("删除叶子 11", 0);
		remove(11);
		emit("删除 11 完成", 6);

		emit("删除有两个孩子的 65（用后继顶替）", 0);
		remove(65);
		emit("删除 65 完成", 6);
		System.out.println("删掉 11 和 65 后: N=" + sz[head] + ", h=" + height[head]);

		head = toAvlTree(head, left, right);        // 转成完全平衡
		emit("整棵树转成完全平衡，新根 " + key[head], 6);
		traceClose();

		System.out.println("toAvlTree 后: N=" + sz[head] + ", h=" + height[head]);
		System.out.println("trace 已写入: " + new File(path).getAbsolutePath());

		if (serve) {
			System.out.println("演示结束，服务再保持 20 秒…");
			Thread.sleep(20000);
		}
	}

	//辅助：按 key 找节点编号，找不到返回 0
	public static int find(int num) {
		int i = head;
		while (i != 0 && key[i] != num) i = key[i] > num ? left[i] : right[i];
		return i;
	}

	//辅助：中序打印
	public static void printInorder(int u) {
		if (u == 0) return;
		printInorder(left[u]);
		System.out.print(key[u] + (count[u] > 1 ? "x" + count[u] : "") + " ");
		printInorder(right[u]);
	}
}

//★ 不想配启动参数时，直接运行这个类（右键 → Run）即可启动实时演示
class RunServer {
	public static void main(String[] args) throws Exception {
		Main.main(new String[]{"--serve"});
	}
}
