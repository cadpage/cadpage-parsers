package net.anei.cadpage.parsers.SD;

import net.anei.cadpage.parsers.GroupBestParser;

public class SDPenningtonCountyParser extends GroupBestParser {

  public SDPenningtonCountyParser() {
    super(new SDPenningtonCountyAParser(), new SDPenningtonCountyBParser());
  }
}
