// Offline mesh QA. Inspect proper surface crossings; exclude shared edges.
#include <algorithm>
#include <cmath>
#include <vector>
#include <cstdint>
#include <numeric>
using namespace std;
struct V{
 double x,y,z;
 V operator-(V b)const{return{x-b.x,y-b.y,z-b.z};}
 V operator+(V b)const{return{x+b.x,y+b.y,z+b.z};}
 V operator*(double k)const{return{x*k,y*k,z*k};}
 double dot(V b)const{return x*b.x+y*b.y+z*b.z;}
 V cross(V b)const{return{y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x};}
 double at(int a)const{return a==0?x:a==1?y:z;}
};
struct AABB{
 V lo={1.e6,1.e6,1.e6},hi={-1.e6,-1.e6,-1.e6};
 void put(V a){lo={min(lo.x,a.x),min(lo.y,a.y),min(lo.z,a.z)}; hi={max(hi.x,a.x),max(hi.y,a.y),max(hi.z,a.z)};}
 bool overlaps(const AABB&b)const{
    return lo.x<=b.hi.x&&hi.x>=b.lo.x&&lo.y<=b.hi.y&&hi.y>=b.lo.y&&lo.z<=b.hi.z&&hi.z>=b.lo.z;
 }
};
struct F{int p[3];};
struct Node: AABB{int start,limit;int left=-1,right=-1;};
struct Tri:AABB{V mean,n;};
struct Test{
 const V*v; const F*f;int n;
 vector<Tri> tri;
 vector<int> keys;vector<Node> nodes;
 int *out,cap,used=0;
 int build(int first,int last){
    int j=(int)nodes.size(); nodes.emplace_back();
    Node &h=nodes[j];h.start=first;h.limit=last;
    for(int k=first;k<last;k++){auto &box=tri[keys[k]];h.put(box.lo);h.put(box.hi);}
    if(last-first>6){
        V d=h.hi-h.lo;
        int axis=d.x>d.y?(d.x>d.z?0:2):(d.y>d.z?1:2);
        int m=(last+first)>>1;
        nth_element(keys.begin()+first,keys.begin()+m,keys.begin()+last,
            [&](int a,int b){return tri[a].mean.at(axis)<tri[b].mean.at(axis);});
        h.left=build(first,m);h.right=build(m,last);
    }
    return j;
 }
 bool cuts(int i,int j)const{
    const auto&a=f[i].p;const auto&b=f[j].p;
    V t=tri[j].n;
    double side[3];
    V x=v[b[0]];
    for(int k=0;k<3;k++)side[k]=(v[a[k]]-x).dot(t);
    for(int k=0;k<3;k++){
        int r=(k+1)%3;
        if(side[k]*side[r]>=0)continue;
        double u=side[k]/(side[k]-side[r]);
        V p=v[a[k]]*(1.-u)+v[a[r]]*u;
        bool ok=true;
        for(int m=0;m<3;m++){V q=v[b[m]]; if((v[b[(m+1)%3]]-q).cross(p-q).dot(t)<0){ok=false;break;}}
        if(ok)return true;
    }
    return false;
 }
 void visit(int i,int idx){
    const Node&h=nodes[idx];if(!tri[i].overlaps(h))return;
    if(h.left>=0){visit(i,h.left);visit(i,h.right);return;}
    for(int k=h.start;k<h.limit;k++){
        int j=keys[k];
        if(j<=i||!tri[i].overlaps(tri[j]))continue;
        bool near=false;for(int a:f[i].p)for(int b:f[j].p)if(a==b)near=true;
        if(!near&&(cuts(i,j)||cuts(j,i))){
           if(used<cap){out[2*used]=i;out[2*used+1]=j;}used++;
        }
    }
 }
 int run(){
    tri.resize(n);keys.resize(n);nodes.reserve(n);
    iota(keys.begin(),keys.end(),0);
    for(int i=0;i<n;i++){
        const auto&p=f[i].p;V a=v[p[0]],b=v[p[1]],c=v[p[2]];
        Tri&t=tri[i];t.n=(b-a).cross(c-a);
        t.mean=(a+b+c)*(1./3.);t.put(a);t.put(b);t.put(c);
    }
    build(0,n);
    for(int i=0;i<n;i++)visit(i,0);
    return used;
 }
};
extern "C" int inspect(const V*v,const F*f,int n,int*out,int cap){Test t{v,f,n};t.out=out;t.cap=cap;return t.run();}
