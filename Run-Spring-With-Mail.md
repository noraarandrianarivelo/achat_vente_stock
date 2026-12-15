export SMTP_HOST=smtp.gmail.com
export SMTP_USERNAME='noahandriamanana@gmail.com'
read -rsp 'Google App Password: ' SMTP_PASSWORD
printf '\n'
export SMTP_PASSWORD
./mvnw spring-boot:run