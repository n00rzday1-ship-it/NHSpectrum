#include "../src/Activity.h"
#include <cassert>

int main() {
  using namespace health;
  Bucket b;
  Trend t;
  const uint8_t ad[]={2,1,6,4,9,'a','b','c'};
  assert(localName(ad,sizeof ad)==key(ad+5,3));
  for (unsigned n=0;n<sizeof ad;++n) assert(!localName(ad,n));
  assert(!localName(ad,32));
  for (int i=0;i<50;++i) b.observe(1,1,-48);
  Result r=b.finish(false,t,false);
  assert(!r.flags && r.count==1 && r.levels[14]==1);
  for (int i=0;i<12;++i) b.observe(i,55,-60);
  assert(b.finish(false,t,false).flags==Flood);
  for (int i=0;i<15;++i) b.observe(i,i+1,-51);
  assert(b.finish(true,t,false).flags==Flood);
  for (int i=0;i<300;++i) b.observe(i,0,-48);
  r=b.finish(false,t,false);
  assert(r.count==256 && r.flags==Flood);
  for (int test=0;test<6;++test) {
    for (int i=0;i<(test==1 ? 1 : 2);++i) {
      b.observe(1,test==2?0:1,-75,true);
      b.observe(test==3?1:2,test==2?0:1,-65,test==4);
    }
    assert(b.finish(test!=5,t,false).flags==(test==0 ? Mixed : 0));
  }
  for (int test=0;test<3;++test) {
    t.reset();
    for (int i=0;i<5;++i) {
      int n=i<3?8:(test==1 && i==3?0:2);
      for (int j=0;j<n;++j) b.observe(j,0,i<3?-61:-80);
      r=b.finish(true,t,test==2 && i==3);
      assert(r.flags==((i==4 && test==0)?Drop:0));
    }
  }
}
