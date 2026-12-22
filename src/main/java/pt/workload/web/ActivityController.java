package pt.workload.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;
import pt.workload.model.summary.Dashboard;
import pt.workload.service.MonthlyWorkSummaryService;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.stream.IntStream;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Controller
class ActivityController {
    private static final List<YearMonth> MONTHS = IntStream.range(0, 12)
            .mapToObj(index -> YearMonth.of(2026, 1).plusMonths(index)).toList();
    private final MonthlyWorkSummaryService summaries;

    ActivityController(MonthlyWorkSummaryService summaries) {
        this.summaries = summaries;
    }

    @GetMapping("/")
    String home() {
        return "redirect:/atividade";
    }

    @GetMapping("/atividade")
    String dashboard() {
        return "forward:/activity.html";
    }

    @GetMapping("/api/atividade")
    @ResponseBody
    Dashboard activity(@RequestParam(defaultValue = "2026-12") String mes) {
        YearMonth selected;
        try {
            selected = YearMonth.parse(mes);
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(BAD_REQUEST, "Usa o formato AAAA-MM.");
        }
        int index = MONTHS.indexOf(selected);
        if (index < 0) {
            throw new ResponseStatusException(BAD_REQUEST, "Escolhe um mês disponível.");
        }
        var monthly = MONTHS.stream().map(summaries::summarize).toList();
        return new Dashboard(monthly, monthly.get(index));
    }
}
