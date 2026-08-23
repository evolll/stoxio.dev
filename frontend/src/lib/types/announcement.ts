import type { Money } from "./market";

export type AnnouncementType = "INFO" | "WARNING" | "MAINTENANCE";
export type AnnouncementVisibility = "NONE" | "FEED" | "BANNER" | "ALL";

export interface AnnouncementVo {
    id: string;
    type: AnnouncementType;
    title: string;
    content: string;
    visibility: AnnouncementVisibility;
    publishedAt: string;
    expiresAt: string | null;
    createdAt: string;
    updatedAt: string;
}

export interface UserAnnouncementVo {
    announcement: AnnouncementVo;
    read: boolean;
}

export interface UnreadCountVo {
    count: number;
}

export interface AnnouncementRequest {
    type: AnnouncementType;
    title: string;
    content?: string;
    visibility?: AnnouncementVisibility;
    publishedAt?: string | null;
    expiresAt?: string | null;
}

// Per-user notification (single recipient), provided by the scheduling backend. Complements the
// broadcast AnnouncementVo above; the bell aggregates both sources.
export type UserNotificationType = "INFO" | "ALERT";

export type UserNotificationDetails =
    | {
          schemaVersion: number;
          kind: "GENERAL";
      }
    | {
          schemaVersion: number;
          kind: "PRICE_ALERT";
          instrumentId: string;
          targetPrice: Money;
          observedPrice: Money;
      };

export interface UserNotificationVo {
    id: string;
    type: UserNotificationType;
    title: string;
    content: string;
    details: UserNotificationDetails;
    link: string | null;
    conversationId: string | null;
    readAt: string | null;
    createdAt: string;
    updatedAt: string;
}
