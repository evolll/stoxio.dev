// Scheduled agent tasks: a trigger (when) paired with an action (what). A reminder/price-alert is a
// STATIC_NOTIFY action (no AI run); a brief/analysis is an AGENT_RUN. Mirrors the backend value model.

export type TaskTriggerType = "ONCE" | "CRON" | "INTERVAL" | "EVENT";

export type TaskActionType = "STATIC_NOTIFY" | "AGENT_RUN";

export type TaskComparator = "GTE" | "LTE";

export type TaskEventMetric =
    | "PRICE"
    | "DAILY_CHANGE_PERCENT"
    | "REALIZED_VOLATILITY_PERCENT"
    | "RSI_6"
    | "RSI_14"
    | "RSI_24"
    | "FUND_PURCHASE_OPEN"
    | "FUND_DAILY_PURCHASE_LIMIT"
    | "PORTFOLIO_CONCENTRATION_PERCENT"
    | "PORTFOLIO_MAX_DRAWDOWN_PERCENT"
    | "PORTFOLIO_ANNUALIZED_VOLATILITY_PERCENT";

export interface TaskEventCondition {
    metric: TaskEventMetric;
    comparator: TaskComparator;
    threshold: number;
}

export type ScheduledTaskStatus = "PENDING" | "RUNNING" | "DONE" | "FAILED";

export interface TaskTrigger {
    type: TaskTriggerType;
    fireAt?: string | null;
    cron?: string | null;
    zone?: string | null;
    intervalSeconds?: number | null;
    eventType?: string | null;
    instrumentId?: string | null;
    eventKey?: string | null;
    eventCondition?: TaskEventCondition | null;
    comparator?: TaskComparator | null;
    threshold?: number | null;
}

export interface TaskAction {
    type: TaskActionType;
    title?: string | null;
    body?: string | null;
    link?: string | null;
    instruction?: string | null;
    modelId?: string | null;
}

export interface DeliverySpec {
    channels: string[];
}

export interface TaskNotificationChannelDelivery {
    channel: string;
    delivered: boolean;
    notificationId?: string | null;
    error?: string | null;
}

export interface TaskNotificationDelivery {
    channels: TaskNotificationChannelDelivery[];
}

export interface ScheduledTaskRunVo {
    id: string;
    taskId: string;
    jobExecutionId: string;
    conversationId: string | null;
    title: string;
    summary: string | null;
    notification: TaskNotificationDelivery | null;
    createdAt: string;
}

export interface ScheduledTaskVo {
    id: string;
    title: string;
    enabled: boolean;
    trigger: TaskTrigger;
    action: TaskAction;
    delivery: DeliverySpec;
    conversationId: string | null;
    lastRun: ScheduledTaskRunVo | null;
    status: ScheduledTaskStatus;
    nextFireAt: string | null;
    lastFiredAt: string | null;
    runCount: number;
    maxRuns: number | null;
    expiresAt: string | null;
}

export interface ScheduledTaskRequest {
    title: string;
    trigger: TaskTrigger;
    action: TaskAction;
    channels?: string[] | null;
    maxRuns?: number | null;
    expiresAt?: string | null;
    enabled?: boolean;
}
