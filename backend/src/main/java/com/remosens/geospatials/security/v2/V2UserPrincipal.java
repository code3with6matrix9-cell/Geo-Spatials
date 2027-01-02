package com.remosens.geospatials.security.v2;

import com.remosens.geospatials.enums.v2.AccountType;

import java.io.Serial;
import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/**
 * Authenticated V2 identity stored in the server-side HTTP session after a
 * successful OTP verification. Authorization decisions still reload the user
 * from the database; the principal only identifies which V2 user is signed in.
 */
public record V2UserPrincipal(
        UUID userId,
        String email,
        AccountType accountType
) implements Principal, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    public String getName() {
        return email;
    }

    @Override
    public String toString() {
        return "V2UserPrincipal[userId=" + userId
                + ", email=<redacted>"
                + ", accountType=" + accountType + "]";
    }
}
