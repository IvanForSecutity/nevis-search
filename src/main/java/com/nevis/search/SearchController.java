package com.nevis.search;

import com.nevis.client.ClientService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SearchController {

    private final ClientService clients;

    SearchController(ClientService clients) {
        this.clients = clients;
    }

    @GetMapping("/search")
    List<SearchHit> search(
            @RequestParam @NotBlank String q,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int limit) {
        return clients.search(q, limit).stream().map(SearchHit::of).toList();
    }
}
