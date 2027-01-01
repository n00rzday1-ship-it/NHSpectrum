#pragma once

#include <stdint.h>
#include <string.h>

// Transient, non-cryptographic grouping keys. No BLE addresses or labels are
// stored beyond a window or sent to the phone.
namespace health {
inline uint32_t key(const uint8_t *bytes, unsigned len, bool binary=false) {
  uint32_t v = 2166136261u;
  bool any = false;
  for (unsigned i=0; i<len; ++i) {
    any |= bytes[i] > 32;
    v = (v ^ bytes[i]) * 16777619u;
  }
  return binary || any ? (v?v:1) : 0;
}
inline uint32_t localName(const uint8_t *ad, unsigned len) {
  if (!ad || len>31) return 0;
  for (unsigned i=0; i<len;) {
    unsigned n=ad[i++];
    if (!n || i+n>len) break;
    if (ad[i]==9 && n>1) return key(ad+i+1,n-1);
    i+=n;
  }
  return 0;
}
enum Flag { Flood=1, Drop=2, Mixed=4 };
struct Result {
  int count=0, peak=-128, flags=0;
  uint16_t levels[20]={};
};

struct Trend {
  int count[3]={}, peak[3]={}, used=0;
  bool weak=false;
  void reset() { used=0; weak=false; }
  bool drop(int n,int power) {
    bool low=used==3;
    for (int i=0; i<used; ++i)
      low &= count[i]>=5 && n*3<=count[i] && power<=peak[i]-15;
    if (low && weak) { reset(); return true; }
    weak=low;
    if (!low) {
      if (used==3) {
        count[0]=count[1]; count[1]=count[2];
        peak[0]=peak[1]; peak[1]=peak[2]; --used;
      }
      count[used]=n; peak[used++]=power;
    }
    return false;
  }
};

class Bucket {
  struct Item { uint32_t id, name; int8_t peak; uint8_t privacy, repeats; };
  Item items[256]={};
  int size=0;
  bool full=false;
public:
  void clear() { memset(items,0,sizeof(items)); size=0; full=false; }
  void observe(uint32_t id,uint32_t name,int8_t power,bool privacy=false) {
    if (power>=0 || power < -127) return;
    for (int i=0;i<size;++i) {
      Item &row=items[i];
      if (row.id!=id) continue;
      if (power>row.peak) row.peak=power;
      if (!row.name && name) { row.name=name; row.privacy=privacy; row.repeats=1; }
      else if (row.name==name && row.privacy==privacy && row.repeats<2) ++row.repeats;
      return;
    }
    if (size==256) { full=true; return; }
    items[size++]={id,name,power,uint8_t(privacy),1};
  }
  Result finish(bool wifi,Trend &trend,bool lost) {
    Result r;
    r.count=size;
    for (int i=0;i<size;++i) {
      int power=items[i].peak;
      if (power>r.peak) r.peak=power;
      int bin=(power+120)/5;
      ++r.levels[bin<0 ? 0 : (bin>19 ? 19 : bin)];
    }
    int distinct=0, strong=0;
    for (int i=0;i<size;++i) {
      const Item &a=items[i];
      if (a.peak>=-50 && a.peak>=r.peak-8) ++strong;
      if (!a.name) continue;
      int repeat=0;
      bool first=true;
      for (int j=0;j<size;++j) {
        const Item &b=items[j];
        if (b.name!=a.name) continue;
        if (b.peak>=-65) ++repeat;
        if (j<i && b.peak>=-55 && b.peak>=r.peak-10) first=false;
        if (wifi && a.privacy!=b.privacy && a.repeats>=2 && b.repeats>=2)
          r.flags |= Mixed;
      }
      if (first && a.peak>=-55 && a.peak>=r.peak-10) ++distinct;
      if (repeat>=12) r.flags |= Flood;
    }
    if (strong>=32 || distinct>=15) r.flags |= Flood;
    if (lost || full || !size || r.flags) trend.reset();
    else if (trend.drop(size,r.peak)) r.flags |= Drop;
    clear();
    return r;
  }
};
}
