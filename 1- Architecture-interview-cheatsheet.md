# Kubernetes Cluster Architecture & Configuration --- Interview Cheat Sheet

> CKA focus: cluster architecture, RBAC, ServiceAccounts, kubeadm,
> CRI/CNI/CSI, CRDs, Helm and Kustomize.

## 1. Kubernetes Architecture

  ---------------------------------------------------------------------------------------------------------------------------
  Component                  One-line explanation    Useful command
  -------------------------- ----------------------- ------------------------------------------------------------------------
  kube-apiserver             Front door of           `kubectl get pods -n kube-system`
                             Kubernetes; handles API 
                             requests and validates  
                             changes.                

  etcd                       Distributed key-value   `kubectl get pods -n kube-system -l component=etcd`
                             store containing        
                             Kubernetes cluster      
                             state.                  

  kube-scheduler             Selects a suitable node `kubectl get pods -n kube-system -l component=kube-scheduler`
                             for each unscheduled    
                             Pod.                    

  kube-controller-manager    Runs controllers that   `kubectl get pods -n kube-system -l component=kube-controller-manager`
                             reconcile actual state  
                             with desired state.     

  cloud-controller-manager   Connects Kubernetes     `kubectl get pods -n kube-system`
                             controllers to          
                             cloud-provider APIs.    

  kubelet                    Node agent that ensures `systemctl status kubelet`
                             assigned Pods and       
                             containers are running. 

  kube-proxy                 Maintains network rules `kubectl get pods -n kube-system -l k8s-app=kube-proxy`
                             for Kubernetes          
                             Services.               

  Container runtime          Software that runs      `kubectl get nodes -o wide`
                             containers, commonly    
                             containerd or CRI-O.    
  ---------------------------------------------------------------------------------------------------------------------------

**Quick inspection**

``` bash
kubectl get nodes -o wide
kubectl get pods -n kube-system -o wide
kubectl describe node <node>
kubectl get --raw='/readyz?verbose'
```

## 2. RBAC

**RBAC controls who can perform which actions on Kubernetes resources.**

  ------------------------------------------------------------------------------------------------------------------------------------
  Object                  One-line explanation    Example command
  ----------------------- ----------------------- ------------------------------------------------------------------------------------
  Role                    Defines permissions     `kubectl create role pod-reader --verb=get,list,watch --resource=pods -n dev`
                          within one namespace.   

  ClusterRole             Defines permissions     `kubectl create clusterrole pod-reader --verb=get,list,watch --resource=pods`
                          across namespaces or    
                          for cluster-scoped      
                          resources.              

  RoleBinding             Grants a Role or        `kubectl create rolebinding read-pods --role=pod-reader --user=john -n dev`
                          ClusterRole's           
                          permissions within one  
                          namespace.              

  ClusterRoleBinding      Grants a ClusterRole's  `kubectl create clusterrolebinding read-pods --clusterrole=pod-reader --user=john`
                          permissions             
                          cluster-wide.           
  ------------------------------------------------------------------------------------------------------------------------------------

**Important:** A RoleBinding that references a ClusterRole still grants
permissions only in the RoleBinding's namespace.

**RBAC checks and inspection**

``` bash
kubectl auth can-i get pods -n dev
kubectl auth can-i delete pods --as=john -n dev
kubectl auth can-i --list -n dev
kubectl get roles,rolebindings -n dev
kubectl get clusterroles,clusterrolebindings
kubectl describe role pod-reader -n dev
```

**Common verbs:** `get` reads a named resource; `list` lists resources;
`watch` watches changes; `create`, `update`, `patch` and `delete` modify
resources.

## 3. ServiceAccounts

  -----------------------------------------------------------------------------------------------
  Concept                 One-line explanation    Command
  ----------------------- ----------------------- -----------------------------------------------
  ServiceAccount          Provides an identity    `kubectl create serviceaccount app-sa -n dev`
                          for an application or   
                          process running in a    
                          Pod.                    

  List ServiceAccounts    Shows ServiceAccounts   `kubectl get serviceaccounts -n dev`
                          in a namespace.         

  Inspect ServiceAccount  Shows ServiceAccount    `kubectl describe sa app-sa -n dev`
                          details.                

  Create token            Requests a short-lived  `kubectl create token app-sa -n dev`
                          token for a             
                          ServiceAccount.         

  Assign to Pod           Sets the identity a Pod `serviceAccountName: app-sa`
                          uses when accessing the 
                          Kubernetes API.         

  Disable token automount Prevents automatic      `automountServiceAccountToken: false`
                          mounting of             
                          ServiceAccount          
                          credentials into a Pod. 
  -----------------------------------------------------------------------------------------------

Example Pod setting:

``` yaml
spec:
  serviceAccountName: app-sa
  automountServiceAccountToken: false
```

**Remember:** A ServiceAccount provides identity; RBAC determines what
that identity is allowed to do.

## 4. kubeadm Cluster Lifecycle

  ----------------------------------------------------------------------------------------------------------------------------------------------------
  Concept                 One-line explanation    Command
  ----------------------- ----------------------- ----------------------------------------------------------------------------------------------------
  Initialize cluster      Sets up a Kubernetes    `sudo kubeadm init`
                          control plane on the    
                          node.                   

  Generate join command   Creates a command and   `sudo kubeadm token create --print-join-command`
                          token for joining a     
                          node.                   

  Join node               Adds a control-plane or `sudo kubeadm join <api-server>:6443 --token <token> --discovery-token-ca-cert-hash sha256:<hash>`
                          worker node using the   
                          generated join command. 

  Check kubeadm version   Displays the installed  `kubeadm version`
                          kubeadm version.        

  Upgrade plan            Shows available upgrade `sudo kubeadm upgrade plan`
                          versions and required   
                          steps.                  

  Upgrade control plane   Applies the selected    `sudo kubeadm upgrade apply v<major>.<minor>.<patch>`
                          control-plane upgrade.  

  Upgrade worker          Updates the local       `sudo kubeadm upgrade node`
                          node's kubeadm-managed  
                          configuration.          
  ----------------------------------------------------------------------------------------------------------------------------------------------------

**Important paths**

``` bash
/etc/kubernetes/manifests/   # Static Pod manifests for control-plane components
/etc/kubernetes/pki/         # Kubernetes certificates and keys
/etc/kubernetes/admin.conf   # Administrator kubeconfig
/var/lib/kubelet/            # kubelet state and configuration data
```

### Node maintenance

  --------------------------------------------------------------------------------------------
  Action                  One-line explanation    Command
  ----------------------- ----------------------- --------------------------------------------
  Cordon                  Marks a node            `kubectl cordon <node>`
                          unschedulable without   
                          evicting existing Pods. 

  Drain                   Evicts eligible Pods    `kubectl drain <node> --ignore-daemonsets`
                          and marks the node      
                          unschedulable for       
                          maintenance.            

  Uncordon                Marks a node            `kubectl uncordon <node>`
                          schedulable again after 
                          maintenance.            
  --------------------------------------------------------------------------------------------

### Upgrade sequence to remember

1.  **Control plane:** upgrade kubeadm → `kubeadm upgrade plan` →
    `kubeadm upgrade apply` → upgrade kubelet/kubectl packages → restart
    kubelet.
2.  **Worker:** drain node → upgrade kubeadm → `kubeadm upgrade node` →
    upgrade kubelet/kubectl packages → restart kubelet → uncordon node.
3.  Upgrade one minor Kubernetes version at a time and follow the
    package instructions for the installed operating system.

``` bash
kubectl drain <node> --ignore-daemonsets
# Upgrade packages using the OS package manager and the version-specific Kubernetes instructions.
sudo systemctl daemon-reload
sudo systemctl restart kubelet
kubectl uncordon <node>
```

**Caution:** Run upgrades only in a suitable lab or maintenance window;
do not run `kubeadm init` on an existing cluster.

## 5. Extension Interfaces

  -----------------------------------------------------------------------------
  Interface               One-line explanation    Examples / inspection
  ----------------------- ----------------------- -----------------------------
  CRI                     Interface through which `containerd`, `CRI-O`;
                          kubelet communicates    `kubectl get nodes -o wide`
                          with the container      
                          runtime.                

  CNI                     Plugin interface that   `Calico`, `Flannel`,
                          provides Pod            `Cilium`;
                          networking.             `kubectl get pods -A`

  CSI                     Plugin interface that   Cloud disk and storage
                          provides persistent     drivers;
                          storage to workloads.   `kubectl get csidrivers`
  -----------------------------------------------------------------------------

**Memory aid:** CRI = runtime; CNI = networking; CSI = storage.

## 6. CRDs and Operators

  ---------------------------------------------------------------------------------
  Concept                 One-line explanation    Command
  ----------------------- ----------------------- ---------------------------------
  CRD                     Extends the Kubernetes  `kubectl get crds`
                          API by registering a    
                          new resource type.      

  Custom resource         An instance of a type   `kubectl get <plural-resource>`
                          defined by a CRD.       

  Inspect CRD             Displays the schema and `kubectl describe crd <name>`
                          configuration of a CRD. 

  Delete CRD              Removes the custom API  `kubectl delete crd <name>`
                          type and its custom     
                          resources.              

  Operator                A controller that       `kubectl get pods -A`
                          automates application   
                          operations using custom 
                          resources.              
  ---------------------------------------------------------------------------------

**Remember:** CRD defines the new API type; a custom resource is an
instance; an Operator/controller watches resources and acts on them.

## 7. Helm

**Helm is a package manager for Kubernetes applications; a Chart is the
package and a Release is an installed instance.**

  --------------------------------------------------------------------------------------------------------
  Task                                Command
  ----------------------------------- --------------------------------------------------------------------
  Add repository                      `helm repo add <name> <url>`

  Update repositories                 `helm repo update`

  Search charts                       `helm search repo <keyword>`

  Install chart                       `helm install <release> <chart> -n <namespace> --create-namespace`

  List releases                       `helm list -A`

  Upgrade release                     `helm upgrade <release> <chart> -n <namespace>`

  View release history                `helm history <release> -n <namespace>`

  Roll back release                   `helm rollback <release> <revision> -n <namespace>`

  Uninstall release                   `helm uninstall <release> -n <namespace>`
  --------------------------------------------------------------------------------------------------------

**Terms:** Chart = package; Release = deployed chart instance;
Repository = collection of charts; `values.yaml` = configurable chart
values.

## 8. Kustomize

**Kustomize customizes Kubernetes YAML using bases and overlays without
requiring a template engine.**

  -----------------------------------------------------------------------------------------
  Concept / task          One-line explanation    Command
  ----------------------- ----------------------- -----------------------------------------
  Base                    Holds common Kubernetes `kubectl kustomize <base-directory>`
                          manifests and a         
                          `kustomization.yaml`.   

  Overlay                 Applies                 `kubectl kustomize <overlay-directory>`
                          environment-specific    
                          patches or changes to a 
                          base.                   

  Apply                   Builds and applies the  `kubectl apply -k <overlay-directory>`
                          customized manifests.   

  Delete                  Deletes resources       `kubectl delete -k <overlay-directory>`
                          rendered from the       
                          Kustomize directory.    
  -----------------------------------------------------------------------------------------

**Memory aid:** Helm packages and manages releases; Kustomize customizes
plain YAML using bases and overlays.

## 9. Rapid Interview Questions

  -----------------------------------------------------------------------
  Question                            Short answer
  ----------------------------------- -----------------------------------
  Role vs ClusterRole?                Role is namespace-scoped;
                                      ClusterRole can grant permissions
                                      across namespaces or on
                                      cluster-scoped resources.

  RoleBinding vs ClusterRoleBinding?  RoleBinding grants access in one
                                      namespace; ClusterRoleBinding
                                      grants ClusterRole permissions
                                      cluster-wide.

  Can a RoleBinding use a             Yes, but the grant remains limited
  ClusterRole?                        to the RoleBinding's namespace.

  User vs ServiceAccount?             A User generally represents a human
                                      or external identity; a
                                      ServiceAccount represents an
                                      application or workload.

  Cordon vs drain?                    Cordon stops new scheduling; drain
                                      also evicts eligible existing Pods.

  What does kubeadm do?               It bootstraps and manages key parts
                                      of a Kubernetes cluster lifecycle.

  What is a static Pod?               A Pod managed directly by kubelet
                                      from a manifest on the node,
                                      commonly used for control-plane
                                      components.

  CRI vs CNI vs CSI?                  Container runtime, Pod networking,
                                      and storage interfaces.

  CRD vs Operator?                    CRD adds an API type; an
                                      Operator/controller automates
                                      actions using custom resources.

  Helm vs Kustomize?                  Helm packages and manages releases;
                                      Kustomize customizes Kubernetes
                                      manifests.

  What does etcd store?               The cluster's persistent state and
                                      configuration data.

  What does the scheduler do?         Selects a suitable node for an
                                      unscheduled Pod; kubelet then runs
                                      it on that node.
  -----------------------------------------------------------------------

## 10. Last-Minute Command Review

``` bash
# Cluster inspection
kubectl get nodes -o wide
kubectl get pods -n kube-system -o wide
kubectl describe node <node>

# RBAC
kubectl auth can-i get pods -n dev
kubectl auth can-i --list -n dev
kubectl get roles,rolebindings -n dev
kubectl get clusterroles,clusterrolebindings

# ServiceAccounts
kubectl create sa <name> -n <namespace>
kubectl create token <name> -n <namespace>

# kubeadm
kubeadm version
kubeadm token create --print-join-command
kubeadm upgrade plan

# Node maintenance
kubectl cordon <node>
kubectl drain <node> --ignore-daemonsets
kubectl uncordon <node>

# CRDs and storage drivers
kubectl get crds
kubectl get csidrivers

# Helm
helm list -A
helm history <release> -n <namespace>
helm rollback <release> <revision> -n <namespace>

# Kustomize
kubectl kustomize <directory>
kubectl apply -k <directory>
kubectl delete -k <directory>
```

> **Interview tip:** Be ready to explain the purpose of each component,
> the scope of each RBAC binding, the drain → upgrade → uncordon
> workflow, and the difference between CRI/CNI/CSI. Practise the
> commands rather than memorizing every YAML field.
