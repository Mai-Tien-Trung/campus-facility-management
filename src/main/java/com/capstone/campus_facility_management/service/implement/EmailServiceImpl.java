package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowEmailType;
import com.capstone.campus_facility_management.common.enums.VenueEmailType;
import com.capstone.campus_facility_management.service.EmailService;
import com.sendgrid.Method;
import com.sendgrid.Request;
import com.sendgrid.Response;
import com.sendgrid.SendGrid;
import com.sendgrid.helpers.mail.Mail;
import com.sendgrid.helpers.mail.objects.Attachments;
import com.sendgrid.helpers.mail.objects.Content;
import com.sendgrid.helpers.mail.objects.Email;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.io.InputStream;
import java.util.Base64;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailServiceImpl implements EmailService {

    private static final String FPT_UNIVERSITY_LOGO_CID = "fpt-university-logo";
    private static final String FPT_UNIVERSITY_LOGO_PATH = "static/email-assets/fpt-university-logo.png";

    private final SendGrid sendGrid;
    private final TemplateEngine templateEngine;

    @Value("${sendgrid.from-email}")
    private String fromEmail;

    @Value("${sendgrid.from-name}")
    private String fromName;

    @Value("${app.email.logo-url:https://res.cloudinary.com/osu0pgzx/image/upload/v1787478741/img-80773955-2b94-4cf9-b5b8-4fe2c47c5151_2.png}")
    private String emailLogoUrl;

    // -------------------------------------------------------
    // GỬI EMAIL TẠO TÀI KHOẢN
    // -------------------------------------------------------
    @Override
    @Async
    public void sendAccountCreated(String toEmail, String loginUrl) {
        try {
            Context ctx = new Context();
            enrichContext(ctx);
            ctx.setVariable("recipientEmail", toEmail);
            ctx.setVariable("loginUrl", loginUrl);
            ctx.setVariable("defaultPassword", "1");

            String htmlBody = templateEngine.process("email-account-created", ctx);
            send(toEmail, "[Campus FM] Tài khoản của bạn đã được tạo", htmlBody);

            log.info("[Email] sendAccountCreated → {} [OK]", toEmail);
        } catch (Exception e) {
            // Không throw — chỉ log để không ảnh hưởng luồng chính
            log.error("[Email] sendAccountCreated → {} [FAILED]: {}", toEmail, e.getMessage());
        }
    }

    // -------------------------------------------------------
    // GỬI EMAIL RESET MẬT KHẨU BỞI ADMIN
    // -------------------------------------------------------
    @Override
    @Async
    public void sendPasswordResetByAdmin(String toEmail, String loginUrl) {
        try {
            Context ctx = new Context();
            enrichContext(ctx);
            ctx.setVariable("recipientEmail", toEmail);
            ctx.setVariable("loginUrl", loginUrl);
            ctx.setVariable("defaultPassword", "1");

            String htmlBody = templateEngine.process("email-password-reset", ctx);
            send(toEmail, "[Campus FM] Mật khẩu của bạn đã được đặt lại", htmlBody);

            log.info("[Email] sendPasswordResetByAdmin → {} [OK]", toEmail);
        } catch (Exception e) {
            log.error("[Email] sendPasswordResetByAdmin → {} [FAILED]: {}", toEmail, e.getMessage());
        }
    }

    // -------------------------------------------------------
    // GỬI EMAIL LINK QUÊN MẬT KHẨU
    // -------------------------------------------------------
    @Override
    @Async
    public void sendPasswordResetLink(String toEmail, String resetUrl) {
        try {
            Context ctx = new Context();
            enrichContext(ctx);
            ctx.setVariable("recipientEmail", toEmail);
            ctx.setVariable("resetUrl", resetUrl);

            String htmlBody = templateEngine.process("email-forgot-password", ctx);
            send(toEmail, "[Campus FM] Yêu cầu đặt lại mật khẩu của bạn", htmlBody);

            log.info("[Email] sendPasswordResetLink → {} [OK]", toEmail);
        } catch (Exception e) {
            log.error("[Email] sendPasswordResetLink → {} [FAILED]: {}", toEmail, e.getMessage());
        }
    }

    // -------------------------------------------------------

    // GỬI EMAIL WORKFLOW ĐƠN MƯỢN
    // -------------------------------------------------------
    @Override
    @Async
    public void sendBorrowEmail(BorrowEmailType type, String toEmail, Map<String, Object> model) {
        if (toEmail == null || toEmail.isBlank()) {
            log.warn("[Email] sendBorrowEmail({}) skipped — recipient missing", type);
            return;
        }
        try {
            Context ctx = buildContext(toEmail, model);

            String htmlBody = templateEngine.process(type.getTemplateName(), ctx);
            send(toEmail, type.getSubject(), htmlBody);

            log.info("[Email] sendBorrowEmail({}) → {} [OK]", type, toEmail);
        } catch (Exception e) {
            log.error("[Email] sendBorrowEmail({}) → {} [FAILED]: {}", type, toEmail, e.getMessage());
        }
    }

    // -------------------------------------------------------

    // GỬI EMAIL WORKFLOW ĐẶT PHÒNG
    // -------------------------------------------------------
    @Override
    @Async
    public void sendVenueBookingEmail(VenueEmailType type, String toEmail, Map<String, Object> model) {
        if (toEmail == null || toEmail.isBlank()) {
            log.warn("[Email] sendVenueBookingEmail({}) skipped — recipient missing", type);
            return;
        }
        try {
            Context ctx = buildContext(toEmail, model);

            String htmlBody = templateEngine.process(type.getTemplateName(), ctx);
            send(toEmail, type.getSubject(), htmlBody);

            log.info("[Email] sendVenueBookingEmail({}) → {} [OK]", type, toEmail);
        } catch (Exception e) {
            log.error("[Email] sendVenueBookingEmail({}) → {} [FAILED]: {}", type, toEmail, e.getMessage());
        }
    }

    private Context buildContext(String toEmail, Map<String, Object> model) {
        Context ctx = new Context();
        enrichContext(ctx);
        if (model != null) {
            model.forEach(ctx::setVariable);
        }
        ctx.setVariable("recipientEmail", toEmail);
        return ctx;
    }

    private void enrichContext(Context ctx) {
        ctx.setVariable("logoUrl", emailLogoUrl);
    }

    // -------------------------------------------------------
    // HELPER — gọi SendGrid API
    // -------------------------------------------------------
    private void send(String toEmail, String subject, String htmlBody) throws Exception {
        Mail mail = new Mail(
                new Email(fromEmail, fromName),
                subject,
                new Email(toEmail),
                new Content("text/html", htmlBody)
        );
        addInlineLogoIfReferenced(mail, htmlBody);

        Request request = new Request();
        request.setMethod(Method.POST);
        request.setEndpoint("mail/send");
        request.setBody(mail.build());

        Response response = sendGrid.api(request);

        if (response.getStatusCode() >= 400) {
            throw new RuntimeException(
                    "SendGrid responded with status " + response.getStatusCode()
                    + ": " + response.getBody()
            );
        }
    }

    private void addInlineLogoIfReferenced(Mail mail, String htmlBody) throws Exception {
        if (htmlBody == null || !htmlBody.contains("cid:" + FPT_UNIVERSITY_LOGO_CID)) {
            return;
        }

        ClassPathResource logoResource = new ClassPathResource(FPT_UNIVERSITY_LOGO_PATH);
        try (InputStream inputStream = logoResource.getInputStream()) {
            Attachments logo = new Attachments();
            logo.setContent(Base64.getEncoder().encodeToString(inputStream.readAllBytes()));
            logo.setType("image/png");
            logo.setFilename("fpt-university-logo.png");
            logo.setDisposition("inline");
            logo.setContentId(FPT_UNIVERSITY_LOGO_CID);
            mail.addAttachments(logo);
        }
    }
}
