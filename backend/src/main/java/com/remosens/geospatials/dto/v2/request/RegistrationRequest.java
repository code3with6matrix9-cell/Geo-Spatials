
package com.remosens.geospatials.dto.v2.request;

import com.remosens.geospatials.enums.v2.AccountType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegistrationRequest(

        @NotBlank(message = "Full name is required")
        @Size(max = 150, message = "Full name cannot exceed 150 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Please provide a valid email address")
        @Size(max = 255, message = "Email cannot exceed 255 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72,
                message = "Password must contain between 8 and 72 characters")
        String password,

        @NotBlank(message = "Mobile number is required")
        @Pattern(
                regexp = "^\\+?[1-9]\\d{6,14}$",
                message = "Please provide a valid mobile number"
        )
        String mobileNumber,

        @NotNull(message = "Account type is required")
        AccountType accountType
) {

    @Override
    public String toString() {
        return "RegistrationRequest[fullName=" + fullName
                + ", email=" + email
                + ", password=<redacted>"
                + ", mobileNumber=" + mobileNumber
                + ", accountType=" + accountType + "]";
    }
}
