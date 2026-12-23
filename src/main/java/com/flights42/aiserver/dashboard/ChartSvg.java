package com.flights42.aiserver.dashboard;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import org.springframework.web.util.HtmlUtils;

/** Renders small bar and pie charts as SVG. */
final class ChartSvg {

    private static final List<String> PALETTE =
            List.of("#3b82f6", "#f97316", "#10b981", "#a855f7", "#f59e0b", "#ef4444", "#0ea5e9", "#22c55e");

    private ChartSvg() {
    }

    static String render(Chart chart) {
        return chart.type() == Chart.Type.bar ? bar(chart) : pie(chart);
    }

    private static String bar(Chart chart) {
        int width = 640, height = 360, top = 48, left = 48, right = 16;
        int seriesCount = chart.series().size(), groupCount = chart.labels().size();
        int bottom = seriesCount > 1 ? 64 : 44;
        double innerWidth = width - left - right, innerHeight = height - top - bottom;
        double baseline = top + innerHeight;
        double max = chart.series().stream().flatMap(s -> s.data().stream()).mapToInt(v -> v).max().orElse(0);
        max = Math.max(1, max);

        double groupWidth = innerWidth / Math.max(1, groupCount);
        double barWidth = groupWidth * 0.7 / seriesCount;
        double groupPadding = (groupWidth - barWidth * seriesCount) / 2;

        var svg = new StringBuilder(title(width, chart.title()));

        for (var tick : ticks(max, 4)) {
            var y = baseline - tick / max * innerHeight;
            svg.append(line(left, left + innerWidth, y, "#e2e8f0"));
            svg.append(label(left - 6, y + 4, num(tick), "#64748b", "end"));
        }

        for (var group = 0; group < groupCount; group++) {
            for (var s = 0; s < seriesCount; s++) {
                var barHeight = chart.series().get(s).data().get(group) / max * innerHeight;
                var x = left + group * groupWidth + groupPadding + s * barWidth;
                svg.append(rect(x, baseline - barHeight, Math.max(0, barWidth - 2), barHeight, color(s)));
            }
            var center = left + group * groupWidth + groupWidth / 2;
            svg.append(label(center, baseline + 18, chart.labels().get(group), "#475569", "middle"));
        }

        svg.append(line(left, left + innerWidth, baseline, "#cbd5e1"));

        // A legend is only needed for more than one series.
        for (var s = 0; seriesCount > 1 && s < seriesCount; s++) {
            svg.append(legendEntry(left + s * 120, height - 16, color(s), chart.series().get(s).label()));
        }

        return svg(width, height, svg);
    }

    private static String pie(Chart chart) {
        int width = 480, height = 270, cx = 320, cy = 152, r = 105;
        var data = chart.series().getFirst().data();
        double total = Math.max(1, data.stream().mapToInt(v -> v).sum());

        var svg = new StringBuilder(title(width, chart.title()));

        var angle = -Math.PI / 2;
        for (var i = 0; i < data.size(); i++) {
            var sweep = data.get(i) / total * Math.PI * 2;
            var start = angle;
            angle += sweep;

            if (data.get(i) == total) { // an arc cannot describe a full circle
                svg.append("<circle cx=\"%d\" cy=\"%d\" r=\"%d\" fill=\"%s\" />".formatted(cx, cy, r, color(i)));
            }
            else if (sweep > 0) {
                svg.append("<path d=\"M %d %d L %s %s A %d %d 0 %d 1 %s %s Z\" fill=\"%s\" />".formatted(
                        cx, cy, num(cx + r * Math.cos(start)), num(cy + r * Math.sin(start)),
                        r, r, sweep > Math.PI ? 1 : 0,
                        num(cx + r * Math.cos(angle)), num(cy + r * Math.sin(angle)), color(i)));
            }

            var percent = Math.round(data.get(i) / total * 100);
            svg.append(legendEntry(24, 56 + i * 20, color(i),
                    "%s — %d (%d%%)".formatted(chart.labels().get(i), data.get(i), percent)));
        }

        return svg(width, height, svg);
    }

    private static String svg(int width, int height, CharSequence content) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 %1$d %2$d" preserveAspectRatio="xMidYMid meet">
                  <rect width="%1$d" height="%2$d" fill="#ffffff" />
                  %3$s
                </svg>
                """.formatted(width, height, content);
    }

    private static String title(int width, String title) {
        return """
                <text x="%s" y="24" text-anchor="middle" font-family="system-ui, sans-serif" font-size="16" font-weight="600" fill="#0f172a">%s</text>
                """.formatted(num(width / 2.0), escape(title));
    }

    private static String label(double x, double y, String text, String color, String anchor) {
        return """
                <text x="%s" y="%s" text-anchor="%s" font-family="system-ui, sans-serif" font-size="11" fill="%s">%s</text>
                """.formatted(num(x), num(y), anchor, color, escape(text));
    }

    private static String legendEntry(double x, double y, String color, String text) {
        return rect(x, y - 9, 10, 10, color) + label(x + 14, y, text, "#475569", "start");
    }

    private static String rect(double x, double y, double width, double height, String color) {
        return """
                <rect x="%s" y="%s" width="%s" height="%s" fill="%s" rx="2" />
                """.formatted(num(x), num(y), num(width), num(height), color);
    }

    private static String line(double x1, double x2, double y, String color) {
        return """
                <line x1="%s" y1="%s" x2="%s" y2="%s" stroke="%s" stroke-width="1" />
                """.formatted(num(x1), num(y), num(x2), num(y), color);
    }

    /** 0, step, 2 * step, ... up to max, with a "nice" step like 1, 2, 5 or 10. */
    private static List<Double> ticks(double max, int count) {
        var rough = max / count;
        var magnitude = Math.pow(10, Math.floor(Math.log10(rough)));
        var ratio = rough / magnitude;
        var step = magnitude * (ratio < 1.5 ? 1 : ratio < 3 ? 2 : ratio < 7 ? 5 : 10);

        var ticks = new ArrayList<Double>();
        for (var value = 0.0; value <= max + step / 2; value += step) {
            ticks.add(value);
        }
        return ticks;
    }

    private static String color(int index) {
        return PALETTE.get(index % PALETTE.size());
    }

    /** At most two decimals, always with a point: 12.5 or 48 */
    private static String num(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8"); // UTF-8: only escapes the markup characters
    }
}
