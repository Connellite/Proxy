package io.github.connellite.proxy.proxy.outbound.dns;

import org.junit.jupiter.api.Test;
import org.xbill.DNS.ARecord;
import org.xbill.DNS.DClass;
import org.xbill.DNS.Message;
import org.xbill.DNS.Name;
import org.xbill.DNS.Section;
import org.xbill.DNS.Type;

import java.net.InetAddress;

import static org.assertj.core.api.Assertions.assertThat;

class PinnedDnsMessagesTest {

    @Test
    void dnsAnswerReadsTheAddress() throws Exception {
        Name name = Name.fromString("example.com.");
        Message response = new Message();
        response.getHeader().setID(7);
        response.addRecord(new ARecord(name, DClass.IN, 60, InetAddress.getByName("1.2.3.4")), Section.ANSWER);
        InetAddress address = PinnedDnsMessages.answer(response.toWire(), Type.A, 7);
        assertThat(address.getHostAddress()).isEqualTo("1.2.3.4");
    }
}
