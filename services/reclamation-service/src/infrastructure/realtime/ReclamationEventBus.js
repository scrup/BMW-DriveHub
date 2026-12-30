import { isStaffRole } from '../../domain/enums/Role.js';

export class ReclamationEventBus {
  constructor() {
    this.subscribers = new Set();
  }

  subscribe({ userId, role, onEvent }) {
    const subscriber = {
      userId,
      role,
      isStaff: isStaffRole(role),
      onEvent,
    };
    this.subscribers.add(subscriber);

    return () => {
      this.subscribers.delete(subscriber);
    };
  }

  publish(event) {
    if (!event || this.subscribers.size === 0) return;

    const payload = {
      type: event.type,
      reclamationId: event.reclamationId,
      clientId: event.clientId,
      timestamp: event.timestamp || new Date().toISOString(),
    };

    for (const subscriber of this.subscribers) {
      if (!subscriber.isStaff && subscriber.userId !== payload.clientId) {
        continue;
      }
      try {
        subscriber.onEvent(payload);
      } catch {
        // Ignore individual broken stream callbacks; cleanup runs on close
      }
    }
  }

  getSubscriberCount() {
    return this.subscribers.size;
  }

  clear() {
    this.subscribers.clear();
  }
}
