package com.molview.app.render;

import com.molview.app.model.Arrow;
import com.molview.app.model.Atom;
import com.molview.app.model.Bond;
import com.molview.app.model.Bracket;
import com.molview.app.model.Bounds;
import com.molview.app.model.ChargeMark;
import com.molview.app.model.ChemDocument;
import com.molview.app.model.ElectronKind;
import com.molview.app.model.ElectronMark;
import com.molview.app.model.ImplicitHydrogens;
import com.molview.app.model.PeriodicTable;
import com.molview.app.model.TextLabel;

import java.util.Locale;

/** Dependency-free scalable vector graphics exporter. */
public final class SvgExporter {
    private static final String SANS = "Segoe UI, Arial, Helvetica, sans-serif";
    private static final long[] POW10 = {1L, 10L, 100L, 1000L, 10_000L, 100_000L};
    private static final String[] FIXED_FORMATS =
            {"%.0f", "%.1f", "%.2f", "%.3f", "%.4f", "%.5f"};

    private SvgExporter() {
    }

    public static String render(ChemDocument document, boolean showCarbonLabels,
                                int width, int height, String backgroundColor) {
        if (document.isEmpty()) {
            throw new IllegalArgumentException("There is nothing to export.");
        }
        Bounds bounds = document.bounds();
        if (bounds == null) {
            bounds = new Bounds(0, 0, width, height);
        }
        double contentWidth = Math.max(80, bounds.width());
        double contentHeight = Math.max(80, bounds.height());
        double padding = Math.min(width, height) * 0.055;
        double availableW = Math.max(10, width - padding * 2);
        double availableH = Math.max(10, height - padding * 2);
        double scale = Math.min(availableW / contentWidth, availableH / contentHeight);
        double offsetX = (width - contentWidth * scale) / 2 - bounds.minX * scale;
        double offsetY = (height - contentHeight * scale) / 2 - bounds.minY * scale;

        StringBuilder svg = new StringBuilder(8192);
        svg.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        svg.append(String.format(Locale.ROOT,
                "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"%d\" height=\"%d\" viewBox=\"0 0 %d %d\">\n",
                width, height, width, height));
        svg.append("  <title>").append(xml(document.getTitle())).append("</title>\n");
        svg.append("  <desc>Chemical structure created with MolView Studio</desc>\n");
        if (backgroundColor != null) {
            svg.append("  <rect width=\"100%\" height=\"100%\" fill=\"")
                    .append(backgroundColor).append("\"/>\n");
        }
        svg.append("  <g transform=\"translate(");
        appendNum3(svg, offsetX);
        svg.append(',');
        appendNum3(svg, offsetY);
        svg.append(") scale(");
        appendNum5(svg, scale);
        svg.append(")\" stroke-linecap=\"round\" stroke-linejoin=\"round\">\n");

        for (Bond bond : document.bonds()) {
            appendBond(svg, bond, document, showCarbonLabels);
        }
        for (Arrow arrow : document.arrows()) {
            appendArrow(svg, arrow);
        }
        for (Bracket bracket : document.brackets()) {
            appendBracket(svg, bracket);
        }
        for (ElectronMark electron : document.electronMarks()) {
            appendElectron(svg, electron, document);
        }
        for (Atom atom : document.atoms()) {
            appendAtom(svg, atom, document, showCarbonLabels);
        }
        for (ChargeMark charge : document.chargeMarks()) {
            appendCharge(svg, charge);
        }
        for (TextLabel label : document.textLabels()) {
            appendTextLabel(svg, label);
        }
        svg.append("  </g>\n</svg>\n");
        return svg.toString();
    }

    private static void appendAtom(StringBuilder svg, Atom atom, ChemDocument document,
                                   boolean showCarbonLabels) {
        if (!ChemRenderer.isLabelVisible(atom, document, showCarbonLabels)) {
            return;
        }
        String color = atom.isGeneric()
                ? (atom.getElementSymbol().equals("R") ? "#7c3aed" : "#0e7490")
                : PeriodicTable.atomColor(atom.getElementSymbol());
        String label = ImplicitHydrogens.label(atom, document);
        String anchor = "middle";
        double textX = atom.getX();
        ImplicitHydrogens.Orientation orientation = ImplicitHydrogens.orientation(atom, document);
        if (!atom.isGeneric() && !"H".equals(atom.getElementSymbol())
                && orientation == ImplicitHydrogens.Orientation.PREFIX) {
            anchor = "end";
            textX = atom.getX() + elementWidth(atom) / 2;
        } else if (!atom.isGeneric() && !"H".equals(atom.getElementSymbol())
                && orientation == ImplicitHydrogens.Orientation.SUFFIX) {
            anchor = "start";
            textX = atom.getX() - elementWidth(atom) / 2;
        }
        svg.append("    <text x=\"");
        appendNum2(svg, textX);
        svg.append("\" y=\"");
        appendNum2(svg, atom.getY() + 0.5);
        svg.append("\" font-family=\"").append(SANS)
                .append("\" font-size=\"18\" font-weight=\"600\" fill=\"")
                .append(color).append("\" text-anchor=\"").append(anchor)
                .append("\" dominant-baseline=\"central\">")
                .append(xml(label)).append("</text>\n");
    }

    private static void appendBond(StringBuilder svg, Bond bond, ChemDocument document,
                                   boolean showCarbonLabels) {
        Atom from = bond.getFrom();
        Atom to = bond.getTo();
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double length = Math.hypot(dx, dy);
        if (length < 0.001) {
            return;
        }
        double ux = dx / length;
        double uy = dy / length;
        double angle = Math.atan2(dy, dx);
        double pad1 = labelBoundaryDistance(from, document, showCarbonLabels, angle);
        double pad2 = labelBoundaryDistance(to, document, showCarbonLabels, angle + Math.PI);
        if (pad1 + pad2 + 4 > length) {
            double scale = Math.max(0, length - 4) / (pad1 + pad2);
            pad1 *= scale;
            pad2 *= scale;
        }
        double sx = from.getX() + ux * pad1;
        double sy = from.getY() + uy * pad1;
        double ex = to.getX() - ux * pad2;
        double ey = to.getY() - uy * pad2;
        double len = Math.hypot(ex - sx, ey - sy);
        if (len < 1) {
            return;
        }
        String color = "#2f3b4c";
        switch (bond.getType()) {
            case SINGLE -> line(svg, sx, sy, ex, ey, color, 2.25, null);
            case DOUBLE -> {
                line(svg, sx, sy, ex, ey, color, 2.25, null);
                double[] secondary = BondGeometry.doubleSecondaryLine(
                        document, bond, sx, sy, ex, ey);
                if (secondary != null) {
                    line(svg, secondary[0], secondary[1], secondary[2], secondary[3],
                            color, 2.25, null);
                }
                for (double[] connector : BondGeometry.doubleJunctionConnectors(
                        document, bond, sx, sy, ex, ey)) {
                    line(svg, connector[0], connector[1], connector[2], connector[3],
                            color, 2.25, null);
                }
            }
            case TRIPLE -> {
                line(svg, sx, sy, sx + ux * len, sy + uy * len, color, 2.25, null);
                double px = -uy * 4;
                double py = ux * 4;
                line(svg, sx + px, sy + py, sx + ux * len + px, sy + uy * len + py, color, 2.25, null);
                line(svg, sx - px, sy - py, sx + ux * len - px, sy + uy * len - py, color, 2.25, null);
            }
            case WEDGE -> {
                double px = -uy * Math.min(7.5, Math.max(4, len * 0.12));
                double py = ux * Math.min(7.5, Math.max(4, len * 0.12));
                svg.append("    <polygon points=\"");
                appendPoint(svg, sx, sy);
                svg.append(' ');
                appendPoint(svg, sx + ux * len + px, sy + uy * len + py);
                svg.append(' ');
                appendPoint(svg, sx + ux * len - px, sy + uy * len - py);
                svg.append("\" fill=\"").append(color).append("\"/>\n");
            }
            case DASHED -> {
                int segments = Math.max(5, (int) (len / 8));
                for (int i = 0; i < segments; i++) {
                    double t = (i + 0.6) / segments;
                    double cx = sx + ux * len * t;
                    double cy = sy + uy * len * t;
                    double half = 1 + 4.8 * t;
                    line(svg, cx + uy * half, cy - ux * half,
                            cx - uy * half, cy + ux * half, color, 1.8, null);
                }
            }
            case WAVY -> {
                StringBuilder path = new StringBuilder();
                int samples = Math.max(24, (int) len / 3);
                for (int i = 0; i <= samples; i++) {
                    double t = i / (double) samples;
                    double wave = Math.sin(t * Math.PI * 10) * 2.9;
                    path.append(i == 0 ? "M" : " L");
                    appendNum2(path, sx + ux * len * t - uy * wave);
                    path.append(',');
                    appendNum2(path, sy + uy * len * t + ux * wave);
                }
                svg.append("    <path d=\"").append(path)
                        .append("\" fill=\"none\" stroke=\"").append(color)
                        .append("\" stroke-width=\"2.25\"/>\n");
            }
            case HYDROGEN -> {
                for (double[] dash : BondGeometry.horizontalDashes(sx, sy, ex, ey)) {
                    line(svg, dash[0], dash[1], dash[2], dash[3],
                            "#64748b", 2, null);
                }
            }
            case AROMATIC, RESONANCE -> {
                line(svg, sx, sy, ex, ey, color, 2.25, null);
                double px = -uy * 3.4;
                double py = ux * 3.4;
                String dash = bond.getType() == com.molview.app.model.BondType.AROMATIC
                        ? "4.5 4" : "1.5 4";
                line(svg, sx + px, sy + py, sx + ux * len + px, sy + uy * len + py,
                        color, 1.9, dash);
            }
        }
    }

    private static void line(StringBuilder svg, double x1, double y1, double x2, double y2,
                             String color, double width, String dash) {
        svg.append("    <line x1=\"");
        appendNum2(svg, x1);
        svg.append("\" y1=\"");
        appendNum2(svg, y1);
        svg.append("\" x2=\"");
        appendNum2(svg, x2);
        svg.append("\" y2=\"");
        appendNum2(svg, y2);
        svg.append("\" stroke=\"").append(color).append("\" stroke-width=\"");
        appendNum2(svg, width);
        svg.append('"');
        if (dash != null) {
            svg.append(" stroke-dasharray=\"").append(dash).append('"');
        }
        svg.append("/>\n");
    }

    private static void appendCharge(StringBuilder svg, ChargeMark charge) {
        String color = switch (charge.getKind()) {
            case POSITIVE -> "#1d4ed8";
            case NEGATIVE -> "#b91c1c";
            case PARTIAL_POSITIVE -> "#b45309";
            case PARTIAL_NEGATIVE -> "#0f766e";
        };
        svg.append("    <text x=\"");
        appendNum2(svg, charge.getX());
        svg.append("\" y=\"");
        appendNum2(svg, charge.getY());
        svg.append("\" font-family=\"").append(SANS)
                .append("\" font-size=\"16\" font-weight=\"700\" fill=\"")
                .append(color)
                .append("\" text-anchor=\"middle\" dominant-baseline=\"central\">")
                .append(xml(charge.getKind().label())).append("</text>\n");
    }

    private static void appendElectron(StringBuilder svg, ElectronMark mark,
                                       ChemDocument document) {
        if (mark.getKind() == ElectronKind.LONE_PAIR) {
            double[] offset = ChemRenderer.lonePairDotOffset(mark, document);
            appendDot(svg, mark.getX() + offset[0], mark.getY() + offset[1], "2.35");
            appendDot(svg, mark.getX() - offset[0], mark.getY() - offset[1], "2.35");
        } else {
            appendDot(svg, mark.getX(), mark.getY(), "2.8");
        }
    }

    private static void appendDot(StringBuilder svg, double cx, double cy, String radius) {
        svg.append("    <circle cx=\"");
        appendNum2(svg, cx);
        svg.append("\" cy=\"");
        appendNum2(svg, cy);
        svg.append("\" r=\"").append(radius).append("\" fill=\"#1f2937\"/>\n");
    }

    private static void appendTextLabel(StringBuilder svg, TextLabel label) {
        svg.append("    <text x=\"");
        appendNum2(svg, label.getX());
        svg.append("\" y=\"");
        appendNum2(svg, label.getY());
        svg.append("\" font-family=\"").append(SANS).append("\" font-size=\"");
        appendNum2(svg, label.getFontSize());
        svg.append("\" font-weight=\"").append(label.isBold() ? "700" : "400")
                .append("\" fill=\"").append(label.getColor())
                .append("\" text-anchor=\"middle\" dominant-baseline=\"central\">")
                .append(xml(label.getText())).append("</text>\n");
    }

    private static void appendArrow(StringBuilder svg, Arrow arrow) {
        String color = "#263244";
        StringBuilder d = new StringBuilder(80);
        if (arrow.isCurved()) {
            d.append('M');
            appendPoint(d, arrow.getX1(), arrow.getY1());
            d.append(" Q");
            appendPoint(d, arrow.getControlX(), arrow.getControlY());
            d.append(' ');
            appendPoint(d, arrow.getX2(), arrow.getY2());
            double[][] points = arrow.curvedPoints();
            double[] previous = points[points.length - 2];
            double[] tip = points[points.length - 1];
            double angle = Math.atan2(tip[1] - previous[1], tip[0] - previous[0]);
            appendArrowHead(svg, tip, angle, arrow.getType().hasFullHead());
        } else {
            d.append('M');
            appendPoint(d, arrow.getX1(), arrow.getY1());
            d.append(" L");
            appendPoint(d, arrow.getX2(), arrow.getY2());
            double angle = Math.atan2(arrow.getY2() - arrow.getY1(),
                    arrow.getX2() - arrow.getX1());
            appendArrowHead(svg, new double[]{arrow.getX2(), arrow.getY2()}, angle,
                    arrow.getType().hasFullHead());
        }
        svg.append("    <path d=\"").append(d)
                .append("\" fill=\"none\" stroke=\"").append(color)
                .append("\" stroke-width=\"2.2\"/>\n");
    }

    private static void appendArrowHead(StringBuilder svg, double[] tip, double angle, boolean full) {
        if (full) {
            double backX = tip[0] - Math.cos(angle) * 13;
            double backY = tip[1] - Math.sin(angle) * 13;
            double px = -Math.sin(angle) * 5.6;
            double py = Math.cos(angle) * 5.6;
            svg.append("    <polygon points=\"");
            appendPoint(svg, tip[0], tip[1]);
            svg.append(' ');
            appendPoint(svg, backX + px, backY + py);
            svg.append(' ');
            appendPoint(svg, backX - px, backY - py);
            svg.append("\" fill=\"#263244\"/>\n");
        } else {
            double backAngle = angle + Math.PI - 0.62;
            double x = tip[0] + Math.cos(backAngle) * 13;
            double y = tip[1] + Math.sin(backAngle) * 13;
            line(svg, tip[0], tip[1], x, y, "#263244", 2.4, null);
            double other = angle + Math.PI + 0.62;
            line(svg, tip[0], tip[1], tip[0] + Math.cos(other) * 5.5,
                    tip[1] + Math.sin(other) * 5.5, "#263244", 1.5, null);
        }
    }

    private static void appendBracket(StringBuilder svg, Bracket bracket) {
        double x = bracket.getX();
        double y = bracket.getY();
        double w = bracket.getWidth();
        double h = bracket.getHeight();
        StringBuilder path = new StringBuilder(320);
        switch (bracket.getType()) {
            case SQUARE -> {
                appendMoveTo(path, x + 14, y);
                appendLineTo(path, x, y);
                appendLineTo(path, x, y + h);
                appendLineTo(path, x + 14, y + h);
                path.append(' ');
                appendMoveTo(path, x + w - 14, y);
                appendLineTo(path, x + w, y);
                appendLineTo(path, x + w, y + h);
                appendLineTo(path, x + w - 14, y + h);
            }
            case ROUND -> {
                appendMoveTo(path, x + 18, y - 1);
                appendQuadTo(path, x - 5, y + h * 0.25, x + 4, y + h * 0.5);
                appendQuadTo(path, x - 5, y + h * 0.75, x + 18, y + h + 1);
                path.append(' ');
                appendMoveTo(path, x + w - 18, y - 1);
                appendQuadTo(path, x + w + 5, y + h * 0.25, x + w - 4, y + h * 0.5);
                appendQuadTo(path, x + w + 5, y + h * 0.75, x + w - 18, y + h + 1);
            }
            case CURLY -> {
                appendMoveTo(path, x + w * 0.2, y);
                appendQuadTo(path, x + w * 0.05, y, x + w * 0.07, y + h * 0.28);
                appendQuadTo(path, x + w * 0.08, y + h * 0.44, x + w * 0.01, y + h * 0.5);
                appendQuadTo(path, x + w * 0.08, y + h * 0.56, x + w * 0.07, y + h * 0.72);
                appendQuadTo(path, x + w * 0.05, y + h, x + w * 0.2, y + h);
                path.append(' ');
                appendMoveTo(path, x + w * 0.8, y);
                appendQuadTo(path, x + w * 0.95, y, x + w * 0.93, y + h * 0.28);
                appendQuadTo(path, x + w * 0.92, y + h * 0.44, x + w * 0.99, y + h * 0.5);
                appendQuadTo(path, x + w * 0.92, y + h * 0.56, x + w * 0.93, y + h * 0.72);
                appendQuadTo(path, x + w * 0.95, y + h, x + w * 0.8, y + h);
            }
        }
        svg.append("    <path d=\"").append(path)
                .append("\" fill=\"none\" stroke=\"#263244\" stroke-width=\"2.1\"/>\n");
        if (!bracket.getLabel().isBlank()) {
            svg.append("    <text x=\"");
            appendNum2(svg, bracket.labelX());
            svg.append("\" y=\"");
            appendNum2(svg, bracket.labelY());
            svg.append("\" font-family=\"").append(SANS)
                    .append("\" font-size=\"16\" font-weight=\"600\" fill=\"#334155\"")
                    .append(" text-anchor=\"middle\" dominant-baseline=\"central\">")
                    .append(xml(bracket.getLabel())).append("</text>\n");
        }
    }

    private static void appendMoveTo(StringBuilder svg, double x, double y) {
        svg.append('M');
        appendPoint(svg, x, y);
    }

    private static void appendLineTo(StringBuilder svg, double x, double y) {
        svg.append(" L");
        appendPoint(svg, x, y);
    }

    private static void appendQuadTo(StringBuilder svg, double cx, double cy, double x, double y) {
        svg.append(" Q");
        appendPoint(svg, cx, cy);
        svg.append(' ');
        appendPoint(svg, x, y);
    }

    private static void appendPoint(StringBuilder svg, double x, double y) {
        appendNum2(svg, x);
        svg.append(',');
        appendNum2(svg, y);
    }

    private static double elementWidth(Atom atom) {
        return Math.max(1, atom.getElementSymbol().length()) * 9.2;
    }

    private static double[] labelXBounds(Atom atom, ChemDocument document) {
        int length = Math.max(1, ImplicitHydrogens.label(atom, document).length());
        double total = 11 + (length - 1) * 9.2;
        ImplicitHydrogens.Orientation orientation = ImplicitHydrogens.orientation(atom, document);
        if (atom.isGeneric() || "H".equals(atom.getElementSymbol())
                || orientation == ImplicitHydrogens.Orientation.CENTER) {
            return new double[]{-total / 2, total / 2};
        }
        double element = elementWidth(atom);
        if (orientation == ImplicitHydrogens.Orientation.PREFIX) {
            return new double[]{element / 2 - total, element / 2};
        }
        return new double[]{-element / 2, total - element / 2};
    }

    private static double labelBoundaryDistance(Atom atom, ChemDocument document,
                                                boolean showCarbonLabels, double angle) {
        if (!ChemRenderer.isLabelVisible(atom, document, showCarbonLabels)) {
            return 0;
        }
        double[] bounds = labelXBounds(atom, document);
        double halfHeight = 10;
        double dx = Math.cos(angle);
        double dy = Math.sin(angle);
        double padding = 3.5;
        double tx = Double.POSITIVE_INFINITY;
        double ty = Double.POSITIVE_INFINITY;
        if (dx > 1e-6) {
            tx = (bounds[1] + padding) / dx;
        } else if (dx < -1e-6) {
            tx = (bounds[0] - padding) / dx;
        }
        if (dy > 1e-6) {
            ty = (halfHeight + padding) / dy;
        } else if (dy < -1e-6) {
            ty = (-halfHeight - padding) / dy;
        }
        double distance = Math.min(tx, ty);
        return Double.isFinite(distance) && distance > 0 ? distance : 0;
    }

    private static void appendNum2(StringBuilder svg, double value) {
        appendFixed(svg, value, 2);
    }

    private static void appendNum3(StringBuilder svg, double value) {
        appendFixed(svg, value, 3);
    }

    private static void appendNum5(StringBuilder svg, double value) {
        appendFixed(svg, value, 5);
    }

    /**
     * Appends {@code value} with exactly {@code decimals} fraction digits, matching
     * {@code String.format(Locale.ROOT, "%." + decimals + "f", value)} without the
     * per-call formatter parsing and allocation. Values whose scaled magnitude is too
     * large or too close to a rounding tie fall back to the exact formatter.
     */
    private static void appendFixed(StringBuilder svg, double value, int decimals) {
        if (!Double.isFinite(value)) {
            svg.append(value);
            return;
        }
        double scaled = value * POW10[decimals];
        double magnitude = Math.abs(scaled);
        if (magnitude >= 1.0e12
                || Math.abs(scaled - Math.floor(scaled) - 0.5) <= Math.max(magnitude, 1.0) * 1.0e-15) {
            svg.append(String.format(Locale.ROOT, FIXED_FORMATS[decimals], value));
            return;
        }
        if ((Double.doubleToRawLongBits(value) & Long.MIN_VALUE) != 0L) {
            svg.append('-');
        }
        long rounded = (long) Math.floor(magnitude + 0.5);
        long divisor = POW10[decimals];
        svg.append(rounded / divisor);
        if (decimals > 0) {
            svg.append('.');
            long fraction = rounded % divisor;
            for (long digit = divisor / 10; digit > 0; digit /= 10) {
                svg.append((char) ('0' + (int) ((fraction / digit) % 10)));
            }
        }
    }

    private static String xml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }
}
