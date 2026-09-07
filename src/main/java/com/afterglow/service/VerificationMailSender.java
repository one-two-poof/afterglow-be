package com.afterglow.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Gmail SMTP(spring.mail.*)로 회원가입 인증 코드를 발송한다. */
@Component
public class VerificationMailSender {

    private final JavaMailSender mailSender;
    private final String fromAddress;

    public VerificationMailSender(JavaMailSender mailSender, @Value("${spring.mail.username:}") String fromAddress) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
    }

    public void sendSignupCode(String toEmail, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(toEmail);
        message.setSubject("[Afterglow] 이메일 인증 코드");
        message.setText("인증 코드: " + code + "\n5분 이내에 앱에 입력해주세요.");
        mailSender.send(message);
    }
}
