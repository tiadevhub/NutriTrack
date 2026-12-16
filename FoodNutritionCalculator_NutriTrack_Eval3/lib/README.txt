JDBC driver folder
------------------
RUN.bat downloads the H2 database driver (h2-2.2.224.jar) into this folder the first time you run it.
If the download fails (no internet), download the jar yourself from
  https://repo1.maven.org/maven2/com/h2database/h2/2.2.224/h2-2.2.224.jar
and save it here as  h2.jar

Using MySQL instead? Put mysql-connector-j-*.jar here and start with:
  -Dnutri.db.url=jdbc:mysql://localhost:3306/nutritrack -Dnutri.db.user=root -Dnutri.db.password=YOURPASSWORD
  -Dnutri.db.driver=com.mysql.cj.jdbc.Driver
(create the empty database first:  CREATE DATABASE nutritrack;)
