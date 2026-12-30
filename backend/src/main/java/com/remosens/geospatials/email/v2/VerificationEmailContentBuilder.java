package com.remosens.geospatials.email.v2;

import org.springframework.stereotype.Component;

@Component
public class VerificationEmailContentBuilder {

    private static final String VERIFICATION_SUBJECT =
            "Verify your GeoSPATIALS email address";

    public EmailContent buildVerificationEmail(String otp) {
        if (otp == null || !otp.matches("\\d{6}")) {
            throw new IllegalArgumentException("Invalid verification code");
        }

        String body = """
                Hello,

                Welcome to GeoSPATIALS.

                Use the following six-digit verification code to confirm the email address for your GeoSPATIALS account:

                %s

                This code expires in 10 minutes. Never share this code with anyone. GeoSPATIALS will never ask you for this code.

                If you did not initiate this registration, you can safely ignore this email. No account changes will be made without verification.

                Regards,
                The GeoSPATIALS Team
                """.formatted(otp);

        return new EmailContent(VERIFICATION_SUBJECT, body);
    }
}
