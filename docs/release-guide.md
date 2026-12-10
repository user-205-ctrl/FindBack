# FindBack 发布与启动指南

## Windows 发布包

1. 解压 `FindBack-1.0-SNAPSHOT-windows.zip` 到可写目录。保留同级的 `FindBack.jar`、`run.bat` 和 `lib/`。
2. 安装 Java 17 或较新的兼容 JDK。可将 Java 加入 PATH，或设置 `JAVA_HOME` 指向 JDK 根目录。
3. 双击 `run.bat`，或从命令行运行它。首次打开正式库时，按界面提示自行设置管理员账户，然后登录。学生使用登录页的「立即注册」。
4. 程序以启动脚本所在目录为工作目录。可使用含中文和空格的解压路径。启事和账号保存在 `data/findback.db`，受管照片保存在 `data/images/`。记住的账号标识保存在数据库旁。复制或更新程序时，保留本机的整个 `data/`。

也可在发布目录运行 `java -jar FindBack.jar`。JAR 的清单通过相对 `lib/` 引用运行依赖。SQLite JDBC 和 FlatLaf 使用各自原有的 JAR，SQLite 原生资源随其 JAR 一同交付。发布包启动只需要 Java。

## 隔离演示

运行 `run.bat --demo`，或运行 `java -jar FindBack.jar --demo`。程序使用 `data/demo/findback.db` 和 `data/demo/images/`，窗口标题带「模拟数据」。首次只为演示库写入两条明确标记为「【演示】」的公开启事。再次启动会读取原有演示数据。演示发布者无分发密码。教师仍需自行设置演示库管理员，并可从注册入口创建用于讲解的学生账号。

演示匹配时，可用演示学生发布一条关于「绿色保温杯」的寻物启事，事件日期填写不晚于演示招领的拾取日期，地点填写「演示校区食堂」。审核后查看推荐。演示认领和双方交接时，使用两个自行注册的演示学生账号实际发布、核实并分别确认。

## 从源码构建

开发环境需要 JDK 17+ 和 Maven 3.9+。在项目根目录执行下列命令。

```powershell
mvn clean verify
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\package-release.ps1
```

Maven 编译 Java 17 字节码，运行 JUnit，在 `target/` 生成应用 JAR 并将运行依赖复制到 `target/lib/`。打包脚本从 POM 读取版本，将已构建的 JAR、运行依赖、启动脚本和本指南写入 `target/FindBack-1.0-SNAPSHOT-windows.zip`。应用 JAR 或 lib 缺失时先完成 Maven 构建。项目内已有完整缓存时，构建可附加 `-o "-Dmaven.repo.local=.maven-cache"`。

日常开发也可运行 `mvn compile exec:java`。测试和试运行可选单独数据库，例如 `mvn "-Dfindback.db.path=target/acceptance/findback.db" compile exec:java`，其图片区随数据库目录隔离。重新构建前，留存要交付的 `target/` 验收日志和截图。

## 公开仓库准备

公开仓库纳入源码、POM、脚本和面向交付的文档。提交前用 `git status --short --ignored` 和 `git diff --cached --name-only` 复核实际暂存文件。对数据库、照片、缓存、CSV 或验收截图使用 `git check-ignore -v 路径` 核对规则。发布 ZIP 可作为 Releases 附件。公开截图应来自注明为模拟数据的隔离环境，并事先检查账号、学号、联系方式及图片。使用实际贡献记录整理提交和分工。
