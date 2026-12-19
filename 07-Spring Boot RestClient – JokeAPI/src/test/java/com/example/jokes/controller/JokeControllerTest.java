package com.example.jokes.controller;

import com.example.jokes.dto.JokeResponse;
import com.example.jokes.service.JokeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClientException;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(JokeController.class)
@Import(GlobalExceptionHandler.class)
class JokeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JokeService jokeService;

    @Test
    void shouldReturnSingleProgrammingJoke() throws Exception {
        JokeResponse singleJoke = new JokeResponse(
                false,
                "Programming",
                "single",
                "A SQL query walks into a bar, walks up to two tables and asks: Can I join you?",
                null,
                null,
                12,
                "en"
        );
        when(jokeService.getProgrammingJoke()).thenReturn(singleJoke);

        mockMvc.perform(get("/api/jokes/programming"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").value(false))
                .andExpect(jsonPath("$.category").value("Programming"))
                .andExpect(jsonPath("$.type").value("single"))
                .andExpect(jsonPath("$.joke").value(singleJoke.joke()))
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.lang").value("en"));
    }

    @Test
    void shouldReturnTwoPartProgrammingJoke() throws Exception {
        JokeResponse twoPartJoke = new JokeResponse(
                false,
                "Programming",
                "twopart",
                null,
                "Why do programmers prefer dark mode?",
                "Because light attracts bugs.",
                58,
                "en"
        );
        when(jokeService.getProgrammingJoke()).thenReturn(twoPartJoke);

        mockMvc.perform(get("/api/jokes/programming"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("twopart"))
                .andExpect(jsonPath("$.setup").value("Why do programmers prefer dark mode?"))
                .andExpect(jsonPath("$.delivery").value("Because light attracts bugs."))
                .andExpect(jsonPath("$.id").value(58));
    }

    @Test
    void shouldReturnBadGatewayWhenUpstreamFails() throws Exception {
        when(jokeService.getProgrammingJoke())
                .thenThrow(new RestClientException("Connection refused"));

        mockMvc.perform(get("/api/jokes/programming"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502))
                .andExpect(jsonPath("$.error").value("Bad Gateway"));
    }
}
