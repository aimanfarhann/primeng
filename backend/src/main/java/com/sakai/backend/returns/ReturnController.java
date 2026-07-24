package com.sakai.backend.returns;

import com.sakai.backend.auth.CurrentUserProvider;
import com.sakai.backend.returns.dto.ReturnDtos.CreateReturnRequest;
import com.sakai.backend.returns.dto.ReturnDtos.ReturnResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Customer-facing returns: request a return, list own returns, cancel. */
@RestController
public class ReturnController {

    private final ReturnService returnService;
    private final CurrentUserProvider currentUserProvider;

    public ReturnController(ReturnService returnService, CurrentUserProvider currentUserProvider) {
        this.returnService = returnService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/api/me/orders/{orderNumber}/returns")
    @ResponseStatus(HttpStatus.CREATED)
    public ReturnResponse request(@PathVariable String orderNumber, @Valid @RequestBody CreateReturnRequest request) {
        return returnService.requestReturn(currentUserProvider.require().getId(), orderNumber, request);
    }

    @GetMapping("/api/me/returns")
    public List<ReturnResponse> myReturns() {
        return returnService.myReturns(currentUserProvider.require().getId());
    }

    @PostMapping("/api/me/returns/{id}/cancel")
    public ReturnResponse cancel(@PathVariable UUID id) {
        return returnService.cancel(currentUserProvider.require().getId(), id);
    }
}
