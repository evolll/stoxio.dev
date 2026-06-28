package com.lamprism.stoxio.agent.snapshot.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

import java.util.Collection;
import java.util.List;

/**
 * @author RollW
 */
@Dao
public interface DirectiveSnapshotDao extends CommonDao<DirectiveSnapshotEntity, Long> {
    List<DirectiveSnapshotEntity> findByMessageIdInOrderByMessageIdAscDirectiveIndexAsc(Collection<String> messageIds);

    void deleteByMessageId(String messageId);
}
