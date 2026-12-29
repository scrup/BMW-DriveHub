package tn.esprit.eventservice.service;

import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.WaitingListEntryResponse;
import tn.esprit.eventservice.enums.WaitingListStatus;

import java.util.List;
import java.util.UUID;

public interface IWaitingListService {

    WaitingListEntryResponse joinWaitingList(UUID eventId, String userId);

    void leaveWaitingList(UUID eventId, String userId);

    WaitingListEntryResponse getMyWaitingListEntry(UUID eventId, String userId);

    List<WaitingListEntryResponse> getMyWaitingLists(String userId);

    EventResponse acceptOffer(UUID eventId, String userId);

    WaitingListEntryResponse declineOffer(UUID eventId, String userId);

    PageResponse<WaitingListEntryResponse> getEventWaitingList(
            UUID eventId,
            WaitingListStatus status,
            int page,
            int pageSize
    );
}
