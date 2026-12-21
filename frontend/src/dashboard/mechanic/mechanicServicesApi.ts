import { read, write } from "../../auth/WorkshopAccount";
import type { Vehicle } from "../owner/vehicles/vehiclesApi";


export const serviceStatusLabels = {
  PENDING: "Pending",
  IN_PROGRESS: "In Progress",
  DONE: "Done",
} as const;

export const offerStatusLabels = {
  PENDING: "Pending",
  ACCEPTED: "Accepted",
  REJECTED: "Rejected",
} as const;

export type ServiceStatus = keyof typeof serviceStatusLabels;

export type ServiceSummary = {
  id: number;
  status: ServiceStatus;
  vehicle: Vehicle;
  serviceType: { name: string };
  scheduledAt: string;
};

export type WorkLogInput = {
  worksAndParts: string;
  minutesSpent: number;
  notes: string;
};

export type ServiceDetail = ServiceSummary & {
  workLogs: (WorkLogInput & { id: number })[];
  statusChanges: {
    id: number;
    fromStatus: ServiceStatus;
    toStatus: ServiceStatus;
    comment: string;
  }[];
  finalCost: number | null;
  finalNotes: string | null;
};


export type OfferInput = { description: string; estimatedCost: number };

export type Offer = OfferInput & {
  id: number;
  status: keyof typeof offerStatusLabels;
};

type ServicePage = { content: ServiceSummary[]; totalPages: number };


export async function getAssignedServices(mechanicId: number, signal: AbortSignal) {
    const services: ServiceSummary[] = [];
    let page = 0;
    let totalPages: number;
    do {
        signal.throwIfAborted();
        const result = await read<ServiceSummary[] | ServicePage>(
            `/api/services?mechanicId=${mechanicId}&page=${page}&size=50`,
            signal,
        );
        if (Array.isArray(result)) return result;
        services.push(...result.content);
        totalPages = result.totalPages;
        page += 1;
    } while (page < totalPages);
    return services;
}


export function getService(id: number, signal: AbortSignal) {
  return read<ServiceDetail>(`/api/services/${id}`, signal);
}

export function startService(id: number, comment: string) {
  return write(`/api/services/${id}/status-changes`, {
    status: "IN_PROGRESS",
    comment,
  });
}

export function addWorkLog(id: number, data: WorkLogInput) {
  return write(`/api/services/${id}/work-logs`, data);
}

export function completeService(
  id: number,
  data: { finalCost: number; finalNotes: string },
) {
  return write(`/api/services/${id}/completion`, data);
}

export function getOffers(id: number, signal: AbortSignal) {
  return read<Offer[]>(`/api/services/${id}/offers`, signal);
}

export function addOffer(id: number, data: OfferInput) {
  return write(`/api/services/${id}/offers`, data);
}
