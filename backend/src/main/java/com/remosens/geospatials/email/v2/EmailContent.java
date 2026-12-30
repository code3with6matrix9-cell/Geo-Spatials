package com.remosens.geospatials.email.v2;

public record EmailContent(
        String subject,
        String body
) {

    @Override
    public String toString() {
        return "EmailContent[subject=" + subject + ", body=<redacted>]";
    }
}
