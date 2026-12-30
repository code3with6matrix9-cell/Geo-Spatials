package com.remosens.geospatials.service.v2;

import com.remosens.geospatials.dto.v2.request.EmailVerificationRequest;
import com.remosens.geospatials.dto.v2.request.ResendVerificationRequest;
import com.remosens.geospatials.dto.v2.response.VerificationResponse;

public interface EmailVerificationService {

    VerificationResponse verifyEmail(EmailVerificationRequest request);

    VerificationResponse resendVerification(ResendVerificationRequest request);
}
