-- 创建数据库
drop database chat_system;
CREATE DATABASE IF NOT EXISTS chat_system DEFAULT CHARACTER SET utf8mb4;
USE chat_system;

-- 用户表
CREATE TABLE IF NOT EXISTS user (
    id INT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(50) NOT NULL UNIQUE,
    password VARCHAR(50) NOT NULL DEFAULT '123456', 
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 聊天记录表
CREATE TABLE IF NOT EXISTS chat_record (
    id INT PRIMARY KEY AUTO_INCREMENT,
    sender VARCHAR(50) NOT NULL,
    receiver VARCHAR(50) NOT NULL, 
    content TEXT NOT NULL,
    send_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 插入测试用户
INSERT INTO user (username) VALUES ('user1'), ('user2'), ('user3') ON DUPLICATE KEY UPDATE username=username;