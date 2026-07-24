package com.sakai.backend.user;

import com.sakai.backend.auth.CurrentUserProvider;
import com.sakai.backend.auth.dto.UserDto;
import com.sakai.backend.user.dto.UpdateProfileRequest;
import jakarta.validation.Valid;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Current customer's profile.
 */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final CurrentUserProvider currentUserProvider;
    private final UserRepository userRepository;

    public MeController(CurrentUserProvider currentUserProvider, UserRepository userRepository) {
        this.currentUserProvider = currentUserProvider;
        this.userRepository = userRepository;
    }

    @GetMapping
    public UserDto me() {
        return UserDto.from(currentUserProvider.require());
    }

    @PatchMapping
    @Transactional
    public UserDto update(@Valid @RequestBody UpdateProfileRequest request) {
        User user = currentUserProvider.require();
        user.setName(request.name().trim());
        return UserDto.from(userRepository.save(user));
    }
}
