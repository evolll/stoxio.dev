import type { VisualDataValue, VisualFormat } from "./types";

export function formatVisualValue(value: VisualDataValue, format: VisualFormat | undefined, locale: string): string {
    if (typeof value === "string") {
        return value;
    }
    const precision = format?.precision;
    const options: Intl.NumberFormatOptions = {
        ...(precision === undefined
            ? { maximumFractionDigits: 2 }
            : { minimumFractionDigits: precision, maximumFractionDigits: precision }),
    };
    if (format?.type === "percent") {
        options.style = "percent";
    } else if (format?.type === "compact") {
        options.notation = "compact";
    }
    const formatted = new Intl.NumberFormat(locale, options).format(value);
    return format?.unit ? `${formatted} ${format.unit}` : formatted;
}
