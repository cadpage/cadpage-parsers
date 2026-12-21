package net.anei.cadpage.parsers.MO;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.anei.cadpage.parsers.MsgParser;
import net.anei.cadpage.parsers.MsgInfo.Data;

/**
 * Cooper County, MO
 */
public class MOCooperCountyParser extends MsgParser {

  public MOCooperCountyParser() {
    super("COOPER COUNTY", "MO");
    setFieldList("CALL CODE DATE TIME ID ADDR APT CITY ST GPS INFO");
  }

  @Override
  public String getFilter() {
    return "no-reply@csprosuite.centralsquarecloudgov.com";
  }

  @Override
  public int getMapFlags() {
    return MAP_FLG_PREFER_GPS;
  }

  private static final Pattern MASTER = Pattern.compile("(?:([A-Z][A-Z0-9]+) )?(\\d\\d/\\d\\d/\\d\\d) (\\d\\d:\\d\\d) (.*?) (CFS\\d\\d-\\d+) (.*?) ([-+]?\\d{2}\\.\\d{6,} [-+]?\\d{2}\\.\\d{6,}|None None) +(.*)");
  private static final Pattern INFO_BRK_PTN = Pattern.compile("[; ]*\\b\\d\\d/\\d\\d/\\d\\d \\d\\d:\\d\\d:\\d\\d - *");

  @Override
  protected boolean parseMsg(String subject, String body, Data data) {

    if (subject.isEmpty()) return false;
    data.strCall = subject;

    Matcher match = MASTER.matcher(body);
    if (!match.matches()) return false;

    data.strCode = getOptGroup(match.group(1));
    data.strDate = match.group(2);
    data.strTime = match.group(3);
    String callId = match.group(4);
    if (!callId.equals("None")) {
      data.strCallId = callId.replace("; ", "/");
    }
    data.strCallId = append(match.group(5), "/", data.strCallId);
    parseAddressCityState(match.group(6).trim(), data);
    setGPSLoc(match.group(7), data);

    String info = match.group(8);
    if (!info.isEmpty() && !info.equals("None")) {
      match = INFO_BRK_PTN.matcher(info);
      if (!match.find()) return false;
      data.strSupp = match.replaceAll("\n").trim();
    }
    return true;
  }

  private static final Pattern STATE_ZIP_PTN = Pattern.compile("([A-Z]{2})(?: +(\\d{5}))?");
  private void parseAddressCityState(String addr, Data data) {
    Parser p = new Parser(addr);
    String city = p.getLastOptional(',');
    Matcher match = STATE_ZIP_PTN.matcher(city);
    if (match.matches()) {
      data.strState = match.group(1);
      String zip = match.group(2);
      city = p.getLastOptional(',');
      if (city.isEmpty() && zip != null) city = zip;
    }
    data.strCity = city;
    parseAddress(p.get(), data);
  }
}
