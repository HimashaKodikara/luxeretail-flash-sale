package com.luxeretail.web;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

class BaseApiExceptionHandlerTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new TestAdvice())
            .build();

    @Test
    void validationIncludesAllFieldMessagesWithoutRejectedValues() throws Exception {
        mvc.perform(post("/requests").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"\",\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.instance").value("/requests"))
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("sku", "quantity")))
                .andExpect(jsonPath("$.errors[*].message", everyItem(not(emptyOrNullString()))))
                .andExpect(jsonPath("$.errors[*].rejectedValue").doesNotExist());
    }

    @Test
    void soldOutPreservesDomainMessageAndConflictStatus() throws Exception {
        mvc.perform(get("/sold-out"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Sold out"))
                .andExpect(jsonPath("$.detail").value("No stock remains"));
    }

    @RestController
    static class TestController {
        @PostMapping("/requests")
        void request(@Valid @RequestBody TestRequest request) {
        }

        @GetMapping("/sold-out")
        void soldOut() {
            throw new IllegalStateException("No stock remains");
        }
    }

    record TestRequest(@NotBlank String sku, @Min(1) int quantity) {
    }

    @RestControllerAdvice
    static class TestAdvice extends BaseApiExceptionHandler {
        @ExceptionHandler(IllegalStateException.class)
        ProblemDetail soldOut(IllegalStateException ex) {
            return soldOutProblem(ex);
        }
    }
}
