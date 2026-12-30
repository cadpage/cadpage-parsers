package net.anei.cadpage.parsers.MO;

import net.anei.cadpage.parsers.MsgInfo.Data;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.anei.cadpage.parsers.SmartAddressParser;


public class MOPikeCountyAParser extends SmartAddressParser {


  public MOPikeCountyAParser() {
    super("PIKE COUNTY", "MO");
    setFieldList("CALL ID ADDR CITY ST APT PLACE INFO GPS X");
  }

  @Override
  public String getFilter() {
    return "no-reply@csprosuite.centralsquarecloudgov.com";
  }

  @Override
  public int getMapFlags() {
    return MAP_FLG_PREFER_GPS;
  }

  private static final Pattern MASTER = Pattern.compile("(CFS\\d\\d-\\d{5}) None +(.*)");
  private static final Pattern TRAIL_GPS_PTN = Pattern.compile("(.*?) +([-+]?\\d\\d\\.\\d{6,} +[-+]?\\d\\d\\.\\d{6,})");
  private static final Pattern INFO_BRK_PTN = Pattern.compile("[; ]*\\b\\d\\d/\\d\\d/\\d\\d \\d\\d:\\d\\d:\\d\\d - Log - *");
  private static final Pattern INFO_BRK2_PTN = Pattern.compile(" +(?=\\d{1,2}\\. )");
  private static final Pattern ADDR_CITY_ST_PTN = Pattern.compile("([^,]*), *([ A-Z]+)(?:, *([A-Z]{2})(?: +(\\d{5}|0))?)?\\b *(.*)");
  private static final Pattern APT_PTN = Pattern.compile("(?:Apartment|House|Unit) *(.*)|(\\d{1,4}[A-Z]?|[A-Z])");

  @Override
  protected boolean parseMsg(String subject, String body, Data data) {
    data.strCall = subject;

    Matcher match = MASTER.matcher(body);
    if (!match.matches()) return false;
    data.strCallId = match.group(1);
    body = match.group(2);

    body = stripTrailingNone(body);
    body = stripTrailCross(body, data);

    match = TRAIL_GPS_PTN.matcher(body);
    if (match.matches()) {
      body = match.group(1);
      setGPSLoc(match.group(2), data);
    }

    body = stripTrailingNone(body);
    String[] parts = INFO_BRK_PTN.split(body);
    body = parts[0];
    for (int jj = 1; jj<parts.length; jj++) {
      String part = parts[jj];
      part = INFO_BRK2_PTN.matcher(part).replaceAll("\n");
      data.strSupp = append(data.strSupp, "\n", part);
    }
    body = stripTrailingNone(body);
    if (data.strCross.isEmpty()) body = stripTrailCross(body, data);

    String place;
    match = ADDR_CITY_ST_PTN.matcher(body);
    if (match.matches()) {
      parseAddress(match.group(1).trim(), data);
      data.strCity = match.group(2).trim();
      data.strState = getOptGroup(match.group(3));
      if (data.strCity.isEmpty()) {
        String zip = match.group(4);
        if (zip != null && zip.length() == 5) data.strCity = zip;
      }
      place = match.group(5);
    } else {
      parseAddress(StartType.START_ADDR, body, data);
      place = getLeft();
    }

    if (!place.isEmpty() && !place.equals("None")) {
      match = APT_PTN.matcher(place);
      if (match.matches()) {
        String apt = match.group(1);
        if (apt == null) apt = match.group(2);
        data.strApt = append(data.strApt, "-", apt);
      } else {
        data.strPlace = place;
      }
    }
    return true;
}

  private static final Pattern TRAIL_X_PTN = Pattern.compile("(.*) +(\\([^()]*\\) and .*\\))");

  private String stripTrailCross(String body, Data data) {
    Matcher match = TRAIL_X_PTN.matcher(body);
    if (match.matches()) {
      body = match.group(1);
      String cross = match.group(2);
      Result res = parseAddress(StartType.START_OTHER, FLAG_ONLY_STREET | FLAG_ONLY_CROSS | FLAG_IGNORE_AT | FLAG_ANCHOR_END, body);
      if (res.isValid()) {
        res.getData(data);
        body = res.getStart();
        data.strCross = append(data.strCross, " ", cross);
      } else {
        int pt = body.lastIndexOf(' ');
        if (pt >= 0) {
          data.strCross = append(body.substring(pt+1), " ", cross);
          body = body.substring(0,pt).trim();
        }
      }
    }
    return body;
  }

  private String stripTrailingNone(String body) {
    while(body.endsWith(" None")) {
      body = body.substring(0, body.length()-5).trim();
    }
    return body;
  }
}