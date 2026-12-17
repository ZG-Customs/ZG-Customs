package hr.fer.zgcustoms.notifications;

public sealed interface NotificationTemplate {
    String eventType();

    String recipientName();

    String actionPath();

    record Welcome(
            String recipientName,
            String roleLabel,
            String actionPath) implements NotificationTemplate {
        @Override
        public String eventType() {
            return "WELCOME";
        }
    }

    record WorkshopApplicationDecision(
            String recipientName,
            String workshopName,
            boolean approved,
            String comment,
            String actionPath) implements NotificationTemplate {
        @Override
        public String eventType() {
            return "WORKSHOP_APPLICATION_DECISION";
        }
    }

    record MembershipDecision(
            String recipientName,
            String workshopName,
            String decision,
            String comment,
            String actionPath) implements NotificationTemplate {
        @Override
        public String eventType() {
            return "MEMBERSHIP_DECISION";
        }
    }

    record BookingDecision(
            String recipientName,
            String workshopName,
            String serviceReference,
            String vehicleLabel,
            String serviceTypeName,
            String decision,
            String scheduledAt,
            String comment,
            String actionPath) implements NotificationTemplate {
        @Override
        public String eventType() {
            return "BOOKING_DECISION";
        }
    }

    record AppointmentProposal(
            String recipientName,
            String workshopName,
            String serviceReference,
            String vehicleLabel,
            String proposedAt,
            String comment,
            String actionPath) implements NotificationTemplate {
        @Override
        public String eventType() {
            return "APPOINTMENT_PROPOSAL";
        }
    }

    record ServiceStatusUpdate(
            String recipientName,
            String workshopName,
            String serviceReference,
            String vehicleLabel,
            String newStatus,
            String comment,
            String actionPath) implements NotificationTemplate {
        @Override
        public String eventType() {
            return "SERVICE_STATUS_UPDATE";
        }
    }

    record AdditionalWorkQuotation(
            String recipientName,
            String workshopName,
            String serviceReference,
            String vehicleLabel,
            String workDescription,
            String estimatedCost,
            String actionPath) implements NotificationTemplate {
        @Override
        public String eventType() {
            return "ADDITIONAL_WORK_QUOTATION";
        }
    }

    record QuotationDecision(
            String recipientName,
            String workshopName,
            String serviceReference,
            String vehicleLabel,
            boolean approved,
            String comment,
            String actionPath) implements NotificationTemplate {
        @Override
        public String eventType() {
            return "QUOTATION_DECISION";
        }
    }

    record ServiceCompleted(
            String recipientName,
            String workshopName,
            String serviceReference,
            String vehicleLabel,
            String summary,
            String finalCost,
            String actionPath) implements NotificationTemplate {
        @Override
        public String eventType() {
            return "SERVICE_COMPLETED";
        }
    }
}
