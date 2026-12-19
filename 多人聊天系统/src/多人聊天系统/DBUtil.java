package 多人聊天系统;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;


public class DBUtil {
    // 数据库配置
    private static final String URL = "jdbc:mysql://localhost:3306/chat_system?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true";
    private static final String USER = "root";
    private static final String PASSWORD = "YOUR_MYSQL_PASSWORD"; // 请改为你自己的 MySQL 密码

    // 加载驱动
    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            System.out.println("MySQL驱动加载成功！");
        } catch (ClassNotFoundException e) {
            System.err.println("加载数据库驱动失败：" + e.getMessage());
            System.err.println("注意：数据库功能将不可用，但聊天功能可以继续使用");
        }
    }

    // 获取数据库连接
    public static Connection getConnection() throws SQLException {
        try {
            return DriverManager.getConnection(URL, USER, PASSWORD);
        } catch (SQLException e) {
            System.err.println("获取数据库连接失败：" + e.getMessage());
            throw e;
        }
    }

    // 关闭资源
    public static void close(Connection conn, PreparedStatement pstmt, ResultSet rs) {
        try {
            if (rs != null) rs.close();
            if (pstmt != null) pstmt.close();
            if (conn != null) conn.close();
        } catch (SQLException e) {
            System.err.println("关闭数据库资源失败：" + e.getMessage());
        }
    }

    // 验证用户登录
    public static boolean validateUser(String username, String password) {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            String sql = "SELECT * FROM `user` WHERE username = ? AND password = ?";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, username);
            pstmt.setString(2, password);
            rs = pstmt.executeQuery();
            boolean valid = rs.next();
            System.out.println("验证用户 " + username + ": " + (valid ? "验证通过" : "用户名或密码错误"));
            return valid;
        } catch (SQLException e) {
            System.err.println("验证用户失败：" + e.getMessage());
            // 数据库连接失败时的处理
            System.err.println("数据库连接失败，允许用户登录（测试模式）");
            return true;
        } finally {
            close(conn, pstmt, rs);
        }
    }

    /**
     * 保存聊天记录
     */
    public static void saveChatRecord(String sender, String receiver, String content) {
        Connection conn = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "INSERT INTO chat_record (sender, receiver, content) VALUES (?, ?, ?)";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, sender);
            pstmt.setString(2, receiver);
            pstmt.setString(3, content);
            pstmt.executeUpdate();
            System.out.println("聊天记录保存成功: " + sender + " -> " + receiver + ": " + content);
        } catch (SQLException e) {
            System.err.println("保存聊天记录失败：" + e.getMessage());
            // 如果数据库异常，只记录错误，不影响聊天功能
        } finally {
            close(conn, pstmt, null);
        }
    }
}