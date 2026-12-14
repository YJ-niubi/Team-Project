-- 最小建库建表：只有用户表，登录接口的地基
-- 执行：mysql -uroot -p < sql/init.sql
CREATE DATABASE IF NOT EXISTS project DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE project;

CREATE TABLE sys_user (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    username   VARCHAR(50)  NOT NULL COMMENT '登录名',
    password   VARCHAR(100) NOT NULL COMMENT '密码（存加密后的值，不存明文）',
    nickname   VARCHAR(50)  DEFAULT NULL COMMENT '昵称',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '注册时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) COMMENT '用户表';
