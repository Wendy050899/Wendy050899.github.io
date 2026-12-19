package 多人聊天系统;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.util.Arrays;
public class ChatClientGUI extends JFrame {
    private static final String SERVER_IP = "localhost";
    private static final int SERVER_PORT = 8889;

    private Socket socket;
    private OutputStreamWriter ow;
    private BufferedReader br;

    private JTextField tfUsername;
    private JPasswordField tfPassword;
    private JTextPane taChat;  // 改为JTextPane以支持富文本
    private JTextField tfMessage;
    private JComboBox<String> cbChatType;
    private JTextField tfTargetUser;
    private static final String TARGET_USER_HINT = "目标用户";
    private JPanel emoticonPanel;  // 表情面板
    private JPanel emoticonContainer;  // 新增：表情面板容器

    public ChatClientGUI() {
        setTitle("多人在线聊天客户端端（支持表情）");
        setSize(600, 500);  // 增加高度以容纳表情面板
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        initComponents();
        initEmoticonPanel();  // 初始化表情面板
        new Thread(this::connectServer).start();
    }

    private void initComponents() {
        JPanel topPanel = new JPanel();
        topPanel.add(new JLabel("用户名："));
        tfUsername = new JTextField(10);
        topPanel.add(tfUsername);

        topPanel.add(new JLabel("密码："));
        tfPassword = new JPasswordField(10);
        topPanel.add(tfPassword);

        JButton btnLogin = new JButton("登录");
        btnLogin.addActionListener(e -> login());
        topPanel.add(btnLogin);

        JButton btnListUsers = new JButton("查看在线用户");
        btnListUsers.addActionListener(e -> listUsers());
        topPanel.add(btnListUsers);

        // 改用JTextPane支持HTML显示表情
        taChat = new JTextPane();
        taChat.setEditable(false);
        taChat.setFont(new Font("微软雅黑", Font.PLAIN, 14));
        taChat.setContentType("text/html");  // 设置为HTML格式
        JScrollPane scrollPane = new JScrollPane(taChat);

        // 表情按钮和面板
        JButton btnEmoticon = new JButton("表情");
        btnEmoticon.addActionListener(e -> toggleEmoticonPanel());

        JPanel bottomPanel = new JPanel(new BorderLayout());
        JPanel inputPanel = new JPanel();
        cbChatType = new JComboBox<>(new String[]{"公聊", "私聊"});
        inputPanel.add(cbChatType);

        tfTargetUser = new JTextField(8);
        setPlaceholder(tfTargetUser, TARGET_USER_HINT);
        tfTargetUser.setEnabled(false);

        inputPanel.add(tfTargetUser);
        inputPanel.add(btnEmoticon);  // 添加表情按钮
        tfMessage = new JTextField(20);
        tfMessage.addActionListener(e -> sendMessage());
        inputPanel.add(tfMessage);
        JButton btnSend = new JButton("发送");
        btnSend.addActionListener(e -> sendMessage());
        inputPanel.add(btnSend);

        cbChatType.addActionListener(e -> {
            String type = (String) cbChatType.getSelectedItem();
            tfTargetUser.setEnabled("私聊".equals(type));
            if ("私聊".equals(type) && tfTargetUser.getText().isEmpty()) {
                setPlaceholder(tfTargetUser, TARGET_USER_HINT);
            }
        });

        // 表情面板容器
        emoticonContainer = new JPanel(new BorderLayout());
        emoticonContainer.setPreferredSize(new Dimension(0, 100));  // 固定高度
        emoticonContainer.setVisible(false);  // 初始隐藏
        bottomPanel.add(emoticonContainer, BorderLayout.NORTH);
        bottomPanel.add(inputPanel, BorderLayout.CENTER);

        add(topPanel, BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);
        add(bottomPanel, BorderLayout.SOUTH);
    }

    // 初始化表情面板
    private void initEmoticonPanel() {
        emoticonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));  // 使用成员变量
        String[] emoticons = EmoticonUtil.getAllEmoticonCodes();
        
        for (String emoticon : emoticons) {
            JButton btn = new JButton(emoticon);
            btn.addActionListener(e -> {
                // 获取当前文本框内容和光标位置
                String currentText = tfMessage.getText();
                int caretPosition = tfMessage.getCaretPosition();
                
                // 在光标位置插入表情代码
                String newText = currentText.substring(0, caretPosition) + 
                               emoticon + 
                               currentText.substring(caretPosition);
                
                // 设置新文本并保持光标位置
                tfMessage.setText(newText);
                tfMessage.setCaretPosition(caretPosition + emoticon.length());
            });
            emoticonPanel.add(btn);
        }
        
        // 将表情面板添加到底部的专用容器中
        emoticonContainer.add(emoticonPanel);
    }

    private void toggleEmoticonPanel() {
        emoticonContainer.setVisible(!emoticonContainer.isVisible());  // 切换容器可见性
    }

    private void setPlaceholder(JTextField textField, String hint) {
        textField.setText(hint);
        textField.setForeground(Color.GRAY);
        textField.setFont(textField.getFont().deriveFont(Font.ITALIC));

        textField.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                if (textField.getText().equals(hint) && textField.isEnabled()) {
                    textField.setText("");
                    textField.setForeground(Color.BLACK);
                    textField.setFont(textField.getFont().deriveFont(Font.PLAIN));
                }
            }

            @Override
            public void focusLost(FocusEvent e) {
                if (textField.getText().isEmpty() && textField.isEnabled()) {
                    textField.setText(hint);
                    textField.setForeground(Color.GRAY);
                    textField.setFont(textField.getFont().deriveFont(Font.ITALIC));
                }
            }
        });
    }


    private void connectServer() {
        try {
            socket = new Socket(SERVER_IP, SERVER_PORT);
            ow = new OutputStreamWriter(socket.getOutputStream(), "UTF-8");
            br = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
            appendMessage("已连接到聊天服务器！");
            System.out.println("客户端已连接到服务器");

            String msg;
            while ((msg = br.readLine()) != null) {
                System.out.println("客户端收到消息: " + msg);
                appendMessage(msg);
            }

            System.out.println("与服务器的连接已断开");
            appendMessage("与服务器的连接已断开");
            SwingUtilities.invokeLater(() -> {
                tfUsername.setEditable(true);
                tfPassword.setEditable(true);
                JOptionPane.showMessageDialog(this, "与服务器的连接已断开，请重新登录");
            });
        } catch (IOException e) {
            System.err.println("连接服务器失败: " + e.getMessage());
            appendMessage("连接服务器失败：" + e.getMessage());
            SwingUtilities.invokeLater(() ->
                    JOptionPane.showMessageDialog(this, "无法连接到服务器，请检查服务器是否运行")
            );
        }
    }

    // 登录
    private void login() {
        String username = tfUsername.getText().trim();
        String password = new String(tfPassword.getPassword()).trim();

        if (username.isEmpty() || password.isEmpty()) {
            JOptionPane.showMessageDialog(this, "用户名和密码不能为空！");
            return;
        }

        try {
            ow.write("login:" + username + ":" + password + "\n");
            ow.flush();
            tfUsername.setEditable(false);
            tfPassword.setEditable(false);
            System.out.println("发送登录请求: " + username);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "登录失败：" + e.getMessage());
        }
    }

    // 发送消息
    private void sendMessage() {
        String content = tfMessage.getText().trim();
        if (content.isEmpty()) {
            JOptionPane.showMessageDialog(this, "消息不能为空！");
            return;
        }
        if (tfUsername.isEditable()) {
            JOptionPane.showMessageDialog(this, "请先登录！");
            return;
        }

        try {
            String type = (String) cbChatType.getSelectedItem();
            if ("公聊".equals(type)) {
                System.out.println("发送公聊消息: " + content);
                ow.write("public:" + content + "\n");
            } else {
                String target = tfTargetUser.getText().trim();
                if (target.isEmpty() || target.equals(TARGET_USER_HINT)) {
                    JOptionPane.showMessageDialog(this, "请输入私聊目标用户！");
                    return;
                }
                System.out.println("发送私聊消息: " + target + " -> " + content);
                ow.write("private:" + target + ":" + content + "\n");
            }
            ow.flush();
            tfMessage.setText("");
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "发送消息失败：" + e.getMessage());
        }
    }

    // 查看在线用户列表
    private void listUsers() {
        if (tfUsername.isEditable()) {
            JOptionPane.showMessageDialog(this, "请先登录！");
            return;
        }

        try {
            ow.write("list\n");
            ow.flush();
            System.out.println("发送查看在线用户请求");
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "请求失败：" + e.getMessage());
        }
    }

    // 向聊天区域追加消息
    private void appendMessage(String msg) {
        SwingUtilities.invokeLater(() -> {
            try {
                String htmlMsg = convertEmoticonsToHtml(msg);
                String current = taChat.getText();
                
                // 初始化HTML结构
                if (current.isEmpty() || !current.startsWith("<html>")) {
                    current = "<html><body></body></html>";
                }
                
                // 在<body>标签内添加新消息
                String updated = current.replace("</body>", htmlMsg + "<br/></body>");
                taChat.setText(updated);
                taChat.setCaretPosition(taChat.getDocument().getLength()); // 滚动到底部
            } catch (Exception e) {
                // 异常时降级为纯文本显示
                taChat.setText(taChat.getText() + msg + "\n");
            }
        });
    }
    // 将表情代码转换为HTML图片标签
    private String convertEmoticonsToHtml(String text) {
        String result = text;
        // 替换所有表情代码为图片标签
        for (String code : EmoticonUtil.getAllEmoticonCodes()) {
            if (result.contains(code)) {
                String path = EmoticonUtil.getEmoticonPath(code);
                // 创建图片标签，设置合适的大小
                String imgTag = String.format("<img src=\"file:%s\" width=\"24\" height=\"24\"/>", path);
                result = result.replace(code, imgTag);
            }
        }
        return result;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ChatClientGUI().setVisible(true));
    }
}