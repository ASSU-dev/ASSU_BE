package com.assu.server.domain.auth.service.profile;

import com.assu.server.domain.auth.dto.profile.PartnerProfileDTO;

public interface PartnerStoreLinker {

    void linkStore(Long partnerId, PartnerProfileDTO profile);
}
