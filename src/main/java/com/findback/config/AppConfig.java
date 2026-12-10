package com.findback.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Properties;

/** 应用名称、品牌文案和版本的统一入口。 */
public final class AppConfig {
    public static final String NAME = "FindBack";
    public static final String CHINESE_NAME = "校园智能失物招领系统";
    public static final String SLOGAN = "Find what matters.";
    public static final String DESIGN_MOTTO = "让遗失有迹可循，让归还有处可寻。";
    public static final String UNIVERSITY = "杭州师范大学";
    public static final String VERSION = loadVersion();
    public static final String DATABASE_PATH_PROPERTY = "findback.db.path";
    private static final Path DEFAULT_DATABASE_PATH = Path.of("data", "findback.db");

    private AppConfig() {
    }

    public static Path getDatabasePath() {
        String configured = System.getProperty(DATABASE_PATH_PROPERTY);
        return configured == null || configured.isBlank() ? DEFAULT_DATABASE_PATH : Path.of(configured);
    }

    private static String loadVersion() {
        // Maven 在复制资源时写入项目版本，升级版本只需要修改 pom.xml。
        try (InputStream input = AppConfig.class.getResourceAsStream("/findback.properties")) {
            if (input == null) {
                throw new IllegalStateException("缺少应用配置 findback.properties");
            }

            Properties properties = new Properties();
            properties.load(new InputStreamReader(input, StandardCharsets.UTF_8));
            String version = properties.getProperty("app.version", "").strip();
            if (version.isEmpty() || version.startsWith("${")) {
                throw new IllegalStateException("应用版本未生成，请先通过 Maven 编译项目");
            }
            return version;
        } catch (IOException exception) {
            throw new IllegalStateException("无法读取 FindBack 应用配置", exception);
        }
    }
}
