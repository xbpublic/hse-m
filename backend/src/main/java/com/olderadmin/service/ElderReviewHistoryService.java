package com.olderadmin.service;

import com.olderadmin.model.ElderReviewHistory;
import com.olderadmin.model.UserAccount;
import com.olderadmin.repository.ElderReviewHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ElderReviewHistoryService {

    private final ElderReviewHistoryRepository elderReviewHistoryRepository;

    public ElderReviewHistory save(UserAccount user,
                                   String actionType,
                                   String fromVerifyStatus,
                                   String toVerifyStatus,
                                   String fromAccountStatus,
                                   String toAccountStatus,
                                   String reviewedBy,
                                   String reviewRemark) {
        ElderReviewHistory history = new ElderReviewHistory();
        history.setUserId(user.getId());
        history.setActionType(actionType);
        history.setFromVerifyStatus(fromVerifyStatus);
        history.setToVerifyStatus(toVerifyStatus);
        history.setFromAccountStatus(fromAccountStatus);
        history.setToAccountStatus(toAccountStatus);
        history.setReviewedBy(reviewedBy);
        history.setReviewRemark(reviewRemark);
        history.setSnapshotRealName(user.getRealName());
        history.setSnapshotMobile(user.getMobile());
        history.setSnapshotGender(user.getGender());
        history.setSnapshotFormerUnit(user.getFormerUnit());
        history.setSnapshotRankLevel(user.getRankLevel());
        return elderReviewHistoryRepository.save(history);
    }

    public List<ElderReviewHistory> listByUserId(Long userId) {
        return elderReviewHistoryRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }
}
