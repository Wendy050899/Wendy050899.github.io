package 多人聊天系统;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

// 处理单个客户端的线程
// 解析客户端指令，处理登录、公聊、私聊逻辑（支持密码验证）
public class ClientHandler implements Runnable {
    private final Socket clientSocket;
    private BufferedReader br;
    private OutputStreamWriter ow;
    private String username;
    private volatile boolean isRunning = true;

    public ClientHandler(Socket socket) {
        this.clientSocket = socket;
        try {
            this.br = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
            this.ow = new OutputStreamWriter(socket.getOutputStream(), "UTF-8");
        } catch (IOException e) {
            System.err.println("初始化客户端流失败：" + e.getMessage());
            closeResources();
        }
    }

    @Override
    public void run() {
        String message;
        try {
            while (isRunning && (message = br.readLine()) != null) {
                System.out.println("收到客户端消息：" + message);

                if (message.startsWith("login:")) {
                    // 解析登录指令
                    String[] loginParts = message.split(":", 3);
                    if (loginParts.length != 3) {
                        sendMessage("登录指令格式错误！正确格式：login:用户名:密码");
                    } else {
                        handleLogin(loginParts[1].trim(), loginParts[2].trim());
                    }
                } else if (message.startsWith("public:")) {
                    handlePublicChat(message.split(":", 2)[1].trim());
                } else if (message.startsWith("private:")) {
                    String[] parts = message.split(":", 3);
                    if (parts.length == 3) {
                        handlePrivateChat(parts[1].trim(), parts[2].trim());
                    } else {
                        sendMessage("私聊指令格式错误！正确格式：private:目标用户名:消息");
                    }
                } else if (message.equals("exit")) {
                    handleExit();
                    break;
                } else if (message.equals("list")) {
                    handleListUsers();
                } else {
                    sendMessage("未知指令！支持的指令：\n1. login:用户名:密码\n2. public:消息\n3. private:目标用户:消息\n4. exit\n5. list");
                }
            }
        } catch (IOException e) {
            System.err.println("客户端连接异常断开：" + e.getMessage());
        } finally {
            handleExit();
            closeResources();
        }
    }

    // 处理用户登录（支持密码验证）
    private void handleLogin(String username, String password) {
        if (username == null || username.isEmpty() || password == null || password.isEmpty()) {
            sendMessage("用户名和密码不能为空！");
            return;
        }

        // 验证用户名和密码是否匹配
        if (!DBUtil.validateUser(username, password)) {
            sendMessage("用户名或密码错误！");
            return;
        }

        synchronized (ChatServer.onlineUsers) {
            if (ChatServer.onlineUsers.containsKey(username)) {
                sendMessage("该用户名已登录！");
                return;
            }

            this.username = username;
            ChatServer.ClientInfo clientInfo = new ChatServer.ClientInfo(clientSocket, username);
            ChatServer.onlineUsers.put(username, clientInfo);

            // 发送登录成功消息
            sendMessage("登录成功！当前在线人数：" + ChatServer.onlineUsers.size());
            sendMessage("在线用户：" + ChatServer.getOnlineUsers());

            String notice = "【系统通知】" + username + " 加入聊天！";
            ChatServer.broadcast(notice, username); // 不发送给新登录用户自己
            sendMessage(notice); // 单独发送给登录用户
            System.out.println("用户 " + username + " 登录成功");
        }
    }

    // 处理公聊消息
    private void handlePublicChat(String content) {
        if (!isLoggedIn()) return;
        if (content.isEmpty()) {
            sendMessage("公聊消息不能为空！");
            return;
        }

        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        String formattedMsg = "[" + time + "] " + username + " (公聊)：" + content;

        System.out.println("用户 " + username + " 发送公聊消息: " + content);

        // 先给发送者自己发一份
        sendMessage("[" + time + "] 你 (公聊)：" + content);

        // 再广播给其他人
        ChatServer.broadcast(formattedMsg, username);

        // 保存聊天记录
        try {
            DBUtil.saveChatRecord(username, "all", content);
        } catch (Exception e) {
            System.err.println("保存聊天记录失败: " + e.getMessage());
        }
    }

    // 处理私聊消息
    private void handlePrivateChat(String targetUser, String content) {
        if (!isLoggedIn()) return;
        if (targetUser.isEmpty() || content.isEmpty()) {
            sendMessage("私聊用户名和消息都不能为空！");
            return;
        }

        if (targetUser.equals(username)) {
            sendMessage("不能给自己发送私聊消息！");
            return;
        }

        ChatServer.ClientInfo targetClientInfo;
        synchronized (ChatServer.onlineUsers) {
            targetClientInfo = ChatServer.onlineUsers.get(targetUser);
            if (targetClientInfo == null) {
                sendMessage("目标用户 " + targetUser + " 不在线！");
                return;
            }
        }

        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        String senderMsg = "[" + time + "] 你 -> " + targetUser + " (私聊)：" + content;
        String receiverMsg = "[" + time + "] " + username + " -> 你 (私聊)：" + content;

        sendMessage(senderMsg);
        ChatServer.sendPrivateMessage(targetUser, receiverMsg);

        try {
            DBUtil.saveChatRecord(username, targetUser, content);
        } catch (Exception e) {
            System.err.println("保存私聊记录失败: " + e.getMessage());
        }
    }

    // 处理用户退出
    private void handleExit() {
        if (username != null) {
            ChatServer.removeUser(username);
            String notice = "【系统通知】" + username + " 离开聊天！";
            ChatServer.broadcast(notice);
            System.out.println("用户 " + username + " 退出");
            sendMessage("已退出聊天！");
        }
        isRunning = false;
    }

    // 处理查看在线用户列表
    private void handleListUsers() {
        if (!isLoggedIn()) return;

        StringBuilder userList = new StringBuilder();
        userList.append("=== 在线用户列表 ===\n");
        userList.append("总人数: ").append(ChatServer.onlineUsers.size()).append("\n");

        for (String user : ChatServer.onlineUsers.keySet()) {
            if (user.equals(username)) {
                userList.append("- ").append(user).append(" (你)\n");
            } else {
                userList.append("- ").append(user).append("\n");
            }
        }

        sendMessage(userList.toString());
    }

    // 校验是否已登录
    private boolean isLoggedIn() {
        if (username == null) {
            sendMessage("请先登录！指令：login:用户名:密码");
            return false;
        }
        return true;
    }

    // 向客户端发送消息
    private void sendMessage(String msg) {
        try {
            if (ow != null && clientSocket != null && !clientSocket.isClosed()) {
                ow.write(msg + "\n");
                ow.flush();
                System.out.println("向客户端 " + username + " 发送消息: " + msg);
            }
        } catch (IOException e) {
            System.err.println("向客户端 " + username + " 发送消息失败：" + e.getMessage());
        }
    }

    // 关闭资源
    private void closeResources() {
        try {
            if (br != null) br.close();
            if (ow != null) ow.close();
            if (clientSocket != null && !clientSocket.isClosed()) clientSocket.close();
        } catch (IOException e) {
            System.err.println("关闭客户端资源失败：" + e.getMessage());
        }
    }
}