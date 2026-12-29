package com.codeguard.auth;

import com.codeguard.common.Enums.Role;
import java.util.UUID;

public record AuthenticatedUser(
        UUID id,
        String email,
        String fullName,
        Role systemRole
) {}
