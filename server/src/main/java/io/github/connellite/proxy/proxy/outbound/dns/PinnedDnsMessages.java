package io.github.connellite.proxy.proxy.outbound.dns;

import lombok.experimental.UtilityClass;
import org.xbill.DNS.AAAARecord;
import org.xbill.DNS.ARecord;
import org.xbill.DNS.DClass;
import org.xbill.DNS.Flags;
import org.xbill.DNS.Message;
import org.xbill.DNS.Name;
import org.xbill.DNS.Rcode;
import org.xbill.DNS.Record;
import org.xbill.DNS.Section;
import org.xbill.DNS.Type;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * One DNS question and the address taken from its answer. No sockets.
 */
@UtilityClass
public class PinnedDnsMessages {

    public static byte[] query(String host, int type, int id) throws IOException {
        Message message = Message.newQuery(Record.newRecord(name(host), type, DClass.IN));
        message.getHeader().setID(id);
        return message.toWire();
    }

    /**
     * @return the first address of {@code type}, or {@code null} when the answer has none
     */
    public static InetAddress answer(byte[] wire, int type, int id) throws IOException {
        Message response = new Message(wire);
        if (response.getHeader().getID() != id) {
            throw new IOException("DNS response id does not match the query");
        }
        int rcode = response.getRcode();
        if (rcode == Rcode.NXDOMAIN) {
            throw new UnknownHostException("DNS name does not exist");
        }
        if (rcode != Rcode.NOERROR) {
            throw new IOException("DNS response " + Rcode.string(rcode));
        }
        if (response.getHeader().getFlag(Flags.TC)) {
            throw new IOException("DNS response truncated");
        }
        for (Record record : response.getSection(Section.ANSWER)) {
            if (type == Type.A && record instanceof ARecord a) {
                return a.getAddress();
            }
            if (type == Type.AAAA && record instanceof AAAARecord aaaa) {
                return aaaa.getAddress();
            }
        }
        return null;
    }

    private static Name name(String host) throws IOException {
        String fqdn = host.endsWith(".") ? host : host + ".";
        return Name.fromString(fqdn);
    }
}
