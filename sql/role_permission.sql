-- 角色-权限表：用于细粒度授权（@PreAuthorize("hasAuthority('order:read')")）
-- 在 hm-user 库执行：mysql -uroot -p hm-user < sql/role_permission.sql
CREATE TABLE IF NOT EXISTS `role_permission` (
    `id`         BIGINT      NOT NULL AUTO_INCREMENT,
    `role`       VARCHAR(32) NOT NULL COMMENT '角色，对应 ROLE_xxx 去掉前缀',
    `permission` VARCHAR(64) NOT NULL COMMENT '权限码，如 order:read',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_role_permission` (`role`, `permission`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb3 COMMENT ='角色权限表';

INSERT IGNORE INTO `role_permission` (`role`, `permission`)
VALUES ('USER', 'cart:read'),
       ('USER', 'cart:write'),
       ('USER', 'order:read'),
       ('USER', 'order:write'),
       ('USER', 'pay:write'),
       ('USER', 'address:read'),
       ('ADMIN', 'user:read'),
       ('ADMIN', 'user:audit'),
       ('ADMIN', 'order:read'),
       ('ADMIN', 'order:write');
