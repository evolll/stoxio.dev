import type { Money, Position } from "@/lib/types";

export function isPositionPriced(position: Position): boolean {
    return position.pricingStatus === "PRICED";
}

export function pricedMoney(position: Position, value: Money): Money | null {
    return isPositionPriced(position) ? value : null;
}

export function pricedNumber(position: Position, value: number): number | null {
    return isPositionPriced(position) ? value : null;
}
