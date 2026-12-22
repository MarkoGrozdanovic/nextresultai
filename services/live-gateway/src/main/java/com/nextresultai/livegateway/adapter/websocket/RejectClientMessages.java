package com.nextresultai.livegateway.adapter.websocket;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.ChannelInterceptor;

/**
 * Lets browsers subscribe, but not send. The simple broker would forward a message from one
 * browser to all others, so anyone could publish false scores.
 */
class RejectClientMessages implements ChannelInterceptor {

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        if (SimpMessageHeaderAccessor.getMessageType(message.getHeaders())
                == SimpMessageType.MESSAGE) {
            throw new MessageDeliveryException(message, "Clients may only subscribe");
        }
        return message;
    }
}
