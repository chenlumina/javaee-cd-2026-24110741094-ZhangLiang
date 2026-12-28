# JavaEE8 / Tomcat 9 运行镜像；WAR 使用本地 `mvnw package` 的构建产物（构建镜像前先执行 `mvnw package`）
FROM tomcat:9.0.117-jdk11-temurin

ENV TZ=Asia/Shanghai
RUN rm -rf /usr/local/tomcat/webapps/*
COPY target/music-web.war /usr/local/tomcat/webapps/music-web.war

EXPOSE 8080