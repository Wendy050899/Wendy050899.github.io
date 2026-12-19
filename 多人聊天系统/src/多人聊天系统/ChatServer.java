package 多人聊天系统;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// 多人在线聊天服务端
//支持多客户端连接，消息转发，兼容NetAssist纯文本客户端
public class ChatServer {
    // 服务端端口
    private static final int PORT = 8889;
    // 使用线程安全的ConcurrentHashMap存储在线用户
    public static final Map<String, ClientInfo> onlineUsers = new ConcurrentHashMap<>();
    // 线程池管理客户端线程（避免频繁创建销毁线程）
    private static final ExecutorService THREAD_POOL = Executors.newCachedThreadPool();

    // 客户端信息包装类
    static class ClientInfo {
        Socket socket;
        String username;

        ClientInfo(Socket socket, String username) {
            this.socket = socket;
            this.username = username;
        }
    }

    public static void main(String[] args) {
        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            System.out.println("聊天服务端已启动，端口：" + PORT);
            System.out.println("等待客户端连接...");

            // 循环监听客户端连接
            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("新客户端连接：" + clientSocket.getInetAddress() + ":" + clientSocket.getPort());

                // 为每个客户端创建独立线程处理
                THREAD_POOL.execute(new ClientHandler(clientSocket));
            }
        } catch (IOException e) {
            System.err.println("服务端启动失败：" + e.getMessage());
            e.printStackTrace();
        } finally {
            THREAD_POOL.shutdown();
        }
    }

    // 广播消息给所有在线用户
    public static void broadcast(String message) {
        System.out.println("=== 开始广播消息 ===");
        System.out.println("消息内容: " + message);
        System.out.println("当前在线用户: " + onlineUsers.keySet());

        if (onlineUsers.isEmpty()) {
            System.out.println("警告：在线用户列表为空！");
            return;
        }

        int successCount = 0;
        List<String> toRemove = new ArrayList<>();

        for (Map.Entry<String, ClientInfo> entry : onlineUsers.entrySet()) {
            String username = entry.getKey();
            ClientInfo clientInfo = entry.getValue();

            System.out.println("正在发送给用户: " + username);

            try {
                // 检查socket是否有效
                if (clientInfo.socket == null || clientInfo.socket.isClosed()) {
                    System.out.println("警告：用户 " + username + " 的socket已关闭");
                    toRemove.add(username);
                    continue;
                }

                if (!clientInfo.socket.isConnected()) {
                    System.out.println("警告：用户 " + username + " 的socket未连接");
                    toRemove.add(username);
                    continue;
                }

                // 发送消息
                java.io.BufferedWriter bw = new java.io.BufferedWriter(
                        new java.io.OutputStreamWriter(clientInfo.socket.getOutputStream(), "UTF-8")
                );
                bw.write(message + "\n");
                bw.flush();
                successCount++;
                System.out.println("✓ 发送给用户 " + username + " 成功");

            } catch (IOException e) {
                System.err.println("✗ 发送给用户 " + username + " 失败: " + e.getMessage());
                toRemove.add(username);
            }
        }

        // 清理失效的用户
        for (String username : toRemove) {
            onlineUsers.remove(username);
            System.out.println("清理失效用户: " + username);
        }

        System.out.println("=== 广播完成，成功发送给 " + successCount + " 个用户 ===");
    }

    // 广播消息给除指定用户外的所有在线用户
    public static void broadcast(String message, String excludeUser) {
        System.out.println("=== 开始广播消息（排除 " + excludeUser + "）===");
        System.out.println("消息内容: " + message);
        System.out.println("当前在线用户: " + onlineUsers.keySet());

        int successCount = 0;
        List<String> toRemove = new ArrayList<>();

        for (Map.Entry<String, ClientInfo> entry : onlineUsers.entrySet()) {
            String username = entry.getKey();
            ClientInfo clientInfo = entry.getValue();

            // 排除指定用户
            if (excludeUser != null && excludeUser.equals(username)) {
                System.out.println("跳过发送给用户: " + username + "（被排除）");
                continue;
            }

            System.out.println("正在发送给用户: " + username);

            try {
                // 检查socket是否有效
                if (clientInfo.socket == null || clientInfo.socket.isClosed()) {
                    System.out.println("警告：用户 " + username + " 的socket已关闭");
                    toRemove.add(username);
                    continue;
                }

                if (!clientInfo.socket.isConnected()) {
                    System.out.println("警告：用户 " + username + " 的socket未连接");
                    toRemove.add(username);
                    continue;
                }

                // 发送消息
                java.io.BufferedWriter bw = new java.io.BufferedWriter(
                        new java.io.OutputStreamWriter(clientInfo.socket.getOutputStream(), "UTF-8")
                );
                bw.write(message + "\n");
                bw.flush();
                successCount++;
                System.out.println("✓ 发送给用户 " + username + " 成功");

            } catch (IOException e) {
                System.err.println("✗ 发送给用户 " + username + " 失败: " + e.getMessage());
                toRemove.add(username);
            }
        }

        // 清理失效的用户
        for (String username : toRemove) {
            onlineUsers.remove(username);
            System.out.println("清理失效用户: " + username);
        }

        System.out.println("=== 广播完成，成功发送给 " + successCount + " 个用户 ===");
    }

    // 私聊消息发送给指定用户
    public static void sendPrivateMessage(String targetUser, String message) {
        ClientInfo clientInfo = onlineUsers.get(targetUser);
        if (clientInfo != null) {
            try {
                // 检查socket是否有效
                if (clientInfo.socket.isClosed() || !clientInfo.socket.isConnected()) {
                    System.out.println("目标用户 " + targetUser + " 连接已断开");
                    onlineUsers.remove(targetUser);
                    return;
                }

                java.io.BufferedWriter bw = new java.io.BufferedWriter(
                        new java.io.OutputStreamWriter(clientInfo.socket.getOutputStream(), "UTF-8")
                );
                bw.write(message + "\n");
                bw.flush();
                System.out.println("私聊消息已发送给 " + targetUser + ": " + message);
            } catch (IOException e) {
                System.err.println("发送私聊消息给 " + targetUser + " 失败：" + e.getMessage());
                onlineUsers.remove(targetUser);
            }
        } else {
            System.out.println("目标用户 " + targetUser + " 不在线");
        }
    }

    // 清理用户连接
    public static void removeUser(String username) {
        ClientInfo clientInfo = onlineUsers.remove(username);
        if (clientInfo != null) {
            try {
                if (!clientInfo.socket.isClosed()) {
                    clientInfo.socket.close();
                }
                System.out.println("用户 " + username + " 已清理");
            } catch (IOException e) {
                System.err.println("关闭用户 " + username + " 的socket失败：" + e.getMessage());
            }
        }
    }

    // 获取在线用户列表
    public static String getOnlineUsers() {
        return String.join(", ", onlineUsers.keySet());
    }
}