package com.lamprism.stoxio.agent.history.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

@Dao
public interface ConversationDao extends CommonDao<ConversationEntity, String> {
}
