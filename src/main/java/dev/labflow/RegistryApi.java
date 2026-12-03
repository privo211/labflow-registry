package dev.labflow;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class RegistryApi {
    static final String CODE = "[A-Za-z0-9][A-Za-z0-9_-]{0,31}";
    private final RegistryService service;

    RegistryApi(RegistryService service) {
        this.service = service;
    }

    record Intake(@NotBlank @Pattern(regexp = CODE) String sampleCode,
                  @NotBlank @Pattern(regexp = CODE) String lotCode) {}
    record Batch(@NotEmpty @Size(max = 100) List<@NotNull @Valid Intake> samples) {}
    record Change(@NotNull SampleStatus status, @NotNull @PositiveOrZero Long expectedVersion,
                  @NotBlank @Size(max = 200) String reason) {}
    record SampleView(String sampleCode, String lotCode, SampleStatus status, long version,
                      LocalDateTime receivedAtUtc) {}
    record EventView(long version, SampleStatus fromStatus, SampleStatus toStatus,
                     String reason, LocalDateTime recordedAtUtc) {}
    record SamplePage(List<SampleView> items, int page, int size, long total) {}
    record ImportResult(int created, int unchanged) {}

    @PostMapping("/samples")
    ResponseEntity<SampleView> create(@Valid @RequestBody Intake input) {
        var result = service.create(input);
        return ResponseEntity.created(URI.create("/api/samples/" + result.sampleCode())).body(result);
    }

    @PostMapping("/imports/samples")
    ImportResult importSamples(@Valid @RequestBody Batch input) {
        return service.importSamples(input.samples());
    }

    @GetMapping("/samples")
    SamplePage list(@RequestParam(required = false) SampleStatus status,
                    @RequestParam(defaultValue = "0") @Min(0) int page,
                    @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(status, page, size);
    }

    @GetMapping("/samples/{code}")
    SampleView get(@PathVariable @Pattern(regexp = CODE) String code) {
        return service.get(code);
    }

    @PostMapping("/samples/{code}/transitions")
    SampleView advance(@PathVariable @Pattern(regexp = CODE) String code, @Valid @RequestBody Change change) {
        return service.advance(code, change);
    }

    @GetMapping("/samples/{code}/events")
    List<EventView> history(@PathVariable @Pattern(regexp = CODE) String code) {
        return service.history(code);
    }

    @GetMapping("/reports/status")
    Map<SampleStatus, Long> report() {
        return service.report();
    }
}
