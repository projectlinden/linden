package io.github.projectlinden.api.circle;

import io.github.projectlinden.core.circle.CircleMember;

import java.util.List;

/**
 * A circle's members, oldest first. An object around the list, so fields can be added later without breaking clients.
 */
public record MemberListResponse(List<MemberResponse> members) {

    static MemberListResponse from(List<CircleMember> members) {
        return new MemberListResponse(members.stream().map(MemberResponse::from).toList());
    }
}
