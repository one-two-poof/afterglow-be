package com.afterglow.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailParseException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** Gmail SMTP(spring.mail.*)로 회원가입 인증 코드를 HTML 메일로 발송한다. */
@Component
public class VerificationMailSender {

    private final JavaMailSender mailSender;
    private final String fromAddress;

    public VerificationMailSender(JavaMailSender mailSender, @Value("${spring.mail.username:}") String fromAddress) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
    }

    public void sendSignupCode(String toEmail, String code) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(toEmail);
            helper.setSubject("[Afterglow] 이메일 인증 코드");
            helper.setText(buildHtml(code), true);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new MailParseException(e);
        }
    }

    private String buildHtml(String code) {
        return """
                <div style="max-width:480px;margin:0 auto;padding:32px 24px;\
                font-family:'Apple SD Gothic Neo','Malgun Gothic',Arial,sans-serif;color:#1f2937;">
                  <div style="text-align:center;font-size:20px;font-weight:700;color:#111827;margin:0 0 24px;">Afterglow</div>
                  <div style="border:1px solid #e5e7eb;border-radius:12px;padding:32px 24px;text-align:center;">
                    <p style="font-size:15px;color:#374151;margin:0 0 20px;">회원가입을 완료하려면 아래 인증 코드를 앱에 입력해주세요.</p>
                    <div style="font-size:34px;font-weight:700;letter-spacing:10px;color:#111827;background:#f9fafb;\
                border-radius:8px;padding:16px 0;margin:0 0 20px;font-family:'Courier New',monospace;">%s</div>
                    <p style="font-size:13px;color:#6b7280;margin:0;">이 코드는 5분간 유효합니다.<br/>본인이 요청한 것이 아니라면 이 메일을 무시하세요.</p>
                  </div>
                  <p style="text-align:center;font-size:12px;color:#9ca3af;margin:24px 0 0;">이 이메일은 Afterglow 회원가입 절차에 따라 발송되었습니다.</p>
                </div>
                """.formatted(code);
    }
}
