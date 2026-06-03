package dev.hadi.etl.report;

import dev.hadi.etl.job.EtlJob;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

/**
 * Exposes the report over HTTP so it is fetchable, not only a file on disk —
 * and lets an external scheduler (systemd timer / cron) trigger a run.
 *
 * <ul>
 *   <li>{@code GET  /reports/latest?day=YYYY-MM-DD} → download the CSV report</li>
 *   <li>{@code POST /reports/run?day=YYYY-MM-DD}    → trigger the ETL run for a day</li>
 * </ul>
 */
@RestController
@RequestMapping("/reports")
public class ReportController {

    private final ReportGenerator reportGenerator;
    private final EtlJob etlJob;

    public ReportController(ReportGenerator reportGenerator, EtlJob etlJob) {
        this.reportGenerator = reportGenerator;
        this.etlJob = etlJob;
    }

    @GetMapping("/latest")
    public ResponseEntity<Resource> latest(
            @RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
            LocalDate day) {

        LocalDate target = (day != null) ? day : LocalDate.now();
        Path file = reportGenerator.locate(target);
        if (!Files.exists(file)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + file.getFileName() + "\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(new FileSystemResource(file));
    }

    @PostMapping("/run")
    public EtlJob.EtlResult run(
            @RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
            LocalDate day) {
        return etlJob.runFor(day != null ? day : LocalDate.now());
    }
}
