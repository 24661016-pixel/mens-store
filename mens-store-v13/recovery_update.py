"""Install email OTP recovery using the store's existing account and reset tables."""


def prepare(root,changes,here,java,res):
    files=here/'recovery'
    def stage(key,data):
        path=root/key
        if path.resolve()!=path or (path.exists() and not path.is_file()):
            raise ValueError('Đường dẫn không an toàn '+key)
        if path.is_file() and data==path.read_bytes():changes.pop(key,None)
        else:changes[key]=data
    def read(key):
        if (root/key).resolve()!=root/key:raise ValueError('Đường dẫn không an toàn '+key)
        return changes[key].decode() if key in changes else (root/key).read_text()
    for key in ('controller/PasswordResetController.java','service/PasswordResetService.java',
                'service/PasswordResetRateLimiter.java','service/PasswordResetMailer.java','model/ResetPasswordForm.java'):
        stage(java+key,(files/key.split('/')[-1]).read_bytes())
    stage('src/test/java/com/example/mens_store/service/PasswordResetServiceTest.java',
          (files/'PasswordResetServiceTest.java').read_bytes())
    customer=res+'templates/customer/'
    for page in ('forgot-password.html','reset-password.html','reset-code.html'):
        stage(customer+page,(files/page).read_bytes())
    stage(res+'static/assets/css/recovery.css',(files/'recovery.css').read_bytes())
    register=customer+'register.html'
    if (root/register).is_file():
        stage(register,read(register).replace('gửi liên kết khôi phục','gửi mã khôi phục').encode())
    config=res+'application.properties'
    settings=read(config)
    if 'spring.mail.properties.mail.smtp.starttls.required=' not in settings:
        settings=settings.rstrip()+"""
# Require TLS and validate the SMTP certificate when using STARTTLS.
spring.mail.properties.mail.smtp.starttls.required=${MAIL_STARTTLS:true}
spring.mail.properties.mail.smtp.ssl.checkserveridentity=true
"""
    stage(config,settings.encode())
    stage('cau-hinh-gmail.py',(files/'cau-hinh-gmail.py').read_bytes())
