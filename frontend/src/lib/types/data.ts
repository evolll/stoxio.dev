export interface DataInstrumentVo {
    code: string;
    name: string;
    type: string;
    region: string;
    watched: boolean;
}

export interface DataQuoteVo {
    code: string;
    tradeDate: string;
    last: number;
    changePercent: number;
    currency: string | null;
}

export interface DataNewsVo {
    id: string;
    title: string;
    category: string;
    source: string;
    publishedAt: string;
}

export interface DataMacroVo {
    indicator: string;
    region: string;
    value: string | null;
    dataDate: string;
}
